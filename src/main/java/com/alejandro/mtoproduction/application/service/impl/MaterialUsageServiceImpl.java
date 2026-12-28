package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.material.MaterialUsageRequest;
import com.alejandro.mtoproduction.application.dto.material.MaterialUsageResponse;
import com.alejandro.mtoproduction.application.exception.NotFoundException;
import com.alejandro.mtoproduction.application.exception.ReportRuleException;
import com.alejandro.mtoproduction.application.exception.StockNotCalledException;
import com.alejandro.mtoproduction.application.exception.StockRejectedException;
import com.alejandro.mtoproduction.application.exception.StockUnavailableException;
import com.alejandro.mtoproduction.application.exception.ValidationException;
import com.alejandro.mtoproduction.application.service.MaterialUsageService;
import com.alejandro.mtoproduction.application.service.StockClient;
import com.alejandro.mtoproduction.application.service.StockClient.StockMaterial;
import com.alejandro.mtoproduction.application.service.StockClient.StockOrigin;
import com.alejandro.mtoproduction.configuration.stock.StockSyncProperties;
import com.alejandro.mtoproduction.domain.model.ReportRules;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReport;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.MaterialSyncStatus;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.MaterialUsage;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.DailyReportRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.MaterialUsageRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import jakarta.persistence.LockModeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

/**
 * Las lineas de material de un parte.
 *
 * <p><b>El almacen nunca se llama con una transaccion abierta.</b> Cada paso es su transaccion corta
 * ({@link TransactionTemplate}), y entre ellas va la llamada a mto-stock: leer lo que hay que sacar, pedir la
 * salida y apuntar como fue. La clave de idempotencia es la propia linea, asi que dos intentos a la vez, o
 * uno repetido tras perder la respuesta, no sacan el material dos veces. Por eso este servicio no es
 * {@code @Transactional}.</p>
 *
 * <p><b>Ni se le espera mas que {@code app.stock.sync.deadline}</b> (10 s, bajo los 15 s del gateway): la
 * conversacion corre en otro hilo y el de la peticion la espera hasta ahi. Lo que se
 * quede sin salir lo recoge la vuelta programada ({@link StockSyncRetryServiceImpl}).</p>
 */
@Service
class MaterialUsageServiceImpl implements MaterialUsageService {

    private static final Logger LOGGER = LoggerFactory.getLogger(MaterialUsageServiceImpl.class);
    static final String IDEMPOTENCY_PREFIX = "mto-production:material-usage:";
    static final String PROJECT_PREFIX = "EP-";
    private static final int ERROR_LENGTH = 1000;

    private final DailyReportRepository reportRepository;
    private final MaterialUsageRepository repository;
    private final ProductionScope scope;
    private final StockClient stock;
    private final Clock clock;
    private final EntityManager entityManager;
    private final TransactionTemplate transaction;
    private final TransactionTemplate readOnly;
    private final IdempotentRequests idempotency;
    /** Un hilo virtual por conversacion con el almacen: quien la espera puede dejar de esperarla. */
    private final ExecutorService conversations = Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("stock-sync-", 0).factory());
    private volatile Duration deadline;

    MaterialUsageServiceImpl(DailyReportRepository reportRepository, MaterialUsageRepository repository, ProductionScope scope,
                             StockClient stock, Clock clock, EntityManager entityManager, PlatformTransactionManager transactionManager,
                             StockSyncProperties syncProperties, IdempotentRequests idempotency) {
        this.deadline = syncProperties.deadline();
        this.idempotency = idempotency;
        this.reportRepository = reportRepository;
        this.repository = repository;
        this.scope = scope;
        this.stock = stock;
        this.clock = clock;
        this.entityManager = entityManager;
        this.transaction = new TransactionTemplate(transactionManager);
        this.readOnly = new TransactionTemplate(transactionManager);
        this.readOnly.setReadOnly(true);
    }

    /** El plazo de la conversacion con el almacen ({@code app.stock.sync.deadline}); los tests lo acortan. */
    void setDeadline(Duration deadline) {
        this.deadline = deadline;
    }

    Duration getDeadline() {
        return deadline;
    }

    /** Lo que hace falta para pedir una salida, leido en su transaccion y usado fuera de ella. */
    private record Pending(UUID reportId, UUID lineId, UUID materialId, UUID warehouseId, BigDecimal quantity, String notes, String reportCode,
                           Long executionPackageId, UUID stockProjectId) {
    }

    @Override
    public List<MaterialUsageResponse> findByReport(UUID reportId) {
        return readOnly.execute(status -> repository.findByReport(reportId).stream().map(MaterialUsageServiceImpl::toResponse).toList());
    }

    @Override
    public MaterialUsageResponse add(UUID reportId, MaterialUsageRequest request) {
        return add(reportId, request, null);
    }

    @Override
    public MaterialUsageResponse add(UUID reportId, MaterialUsageRequest request, String idempotencyKey) {
        // La copia del material se pide antes de abrir la transaccion. Si el almacen no contesta, la linea se
        // apunta sin ella: lo que importa son los ids, y el nombre lo pintan las pantallas.
        StockMaterial material = lookUp(request.materialId());
        return transaction.execute(status -> {
            // Lo primero de la transaccion: si esta clave ya apunto su linea, es esa, tal como esta ahora.
            Optional<List<UUID>> before = idempotency.claim(IdempotentRequests.ADD_MATERIAL, idempotencyKey, reportId, request);
            if (before.isPresent()) {
                return toResponse(lineOf(reportId, before.get().getFirst()));
            }
            DailyReport report = editable(reportId);
            MaterialUsage usage = repository.saveAndFlush(MaterialUsage.builder()
                    .report(report)
                    .materialId(request.materialId())
                    .materialCode(material == null ? null : material.code())
                    .materialName(material == null ? null : material.name())
                    .unitOfMeasure(material == null ? null : material.unitOfMeasure())
                    .warehouseId(request.warehouseId())
                    .quantity(request.quantity())
                    .notes(request.notes() == null || request.notes().isBlank() ? null : request.notes().trim())
                    .build());
            touch(report);
            idempotency.complete(IdempotentRequests.ADD_MATERIAL, idempotencyKey, List.of(usage.getId()));
            return toResponse(usage);
        });
    }

    @Override
    public void delete(UUID reportId, UUID lineId) {
        transaction.executeWithoutResult(status -> {
            DailyReport report = editable(reportId);
            MaterialUsage usage = lineOf(reportId, lineId);
            requireRemovable(report, usage);
            repository.delete(usage);
            repository.flush();
            touch(report);
        });
    }

    @Override
    public MaterialUsageResponse sync(UUID reportId, UUID lineId) {
        Pending pending = transaction.execute(status -> {
            DailyReport report = locked(reportId);
            scope.requireCanWrite(report.getTeam());
            if (!report.getStatus().counts()) {
                throw new ReportRuleException("Daily report %s: its materials leave the warehouse when it is submitted".formatted(report.getCode()));
            }
            MaterialUsage usage = lineOf(reportId, lineId);
            return usage.getStockStatus().isSynced() ? null : pendingOf(report, usage);
        });
        if (pending != null) {
            converse(List.of(pending), new HashMap<>());
        }
        return readOnly.execute(status -> toResponse(lineOf(reportId, lineId)));
    }

    /** Como quedo una linea tras reintentarla, y si el almacen contesto (si no, la vuelta para ahi). */
    record Retried(MaterialSyncStatus status, boolean answered) {
    }

    /**
     * La salida de una linea para la vuelta programada ({@link StockSyncRetryServiceImpl}): como {@link #sync},
     * sin ambito (no hay persona detras) y solo si la linea sigue esperando en un parte enviado o aprobado, o
     * si esta en duda, este como este su parte: confirmar con la misma clave y el mismo cuerpo lo que ya se
     * pidio no saca nada nuevo, y un parte devuelto a borrador no se queda con una linea que nadie liquida.
     *
     * @param projects los proyectos ya buscados en esta vuelta, por paquete
     */
    Retried retry(UUID reportId, UUID lineId, Map<Long, Optional<UUID>> projects) {
        Pending pending = transaction.execute(status -> {
            DailyReport report = locked(reportId);
            MaterialUsage usage = lineOf(reportId, lineId);
            MaterialSyncStatus stockStatus = usage.getStockStatus();
            boolean waiting = stockStatus == MaterialSyncStatus.PENDING || stockStatus == MaterialSyncStatus.FAILED;
            return (report.getStatus().counts() && waiting) || inDoubt(usage) ? pendingOf(report, usage) : null;
        });
        boolean answered = pending == null || converse(List.of(pending), projects);
        return new Retried(readOnly.execute(status -> lineOf(reportId, lineId).getStockStatus()), answered);
    }

    @Override
    public void syncReport(UUID reportId) {
        try {
            List<Pending> pending = readOnly.execute(status -> reportRepository.findById(reportId)
                    .filter(report -> report.getStatus().counts())
                    .map(report -> repository.findByReport(reportId).stream()
                            .filter(usage -> !usage.getStockStatus().isSynced())
                            .map(usage -> pendingOf(report, usage)).toList())
                    .orElse(List.of()));
            if (pending != null && !converse(pending, new HashMap<>())) {
                // El almacen no contesta, o no a tiempo: las demas se quedan como estan y las recoge la vuelta
                // programada. Esperar a cada una pasaria del tiempo que el gateway da a la peticion que envio el parte.
                LOGGER.warn("mto-stock did not answer in time for daily report {}: its remaining material lines wait", reportId);
            }
        } catch (RuntimeException failure) {
            // Enviar el parte no falla por su material: las lineas se quedan como estaban y se sincronizan despues.
            LOGGER.warn("The materials of daily report {} could not be sent to mto-stock: {}", reportId, failure.toString());
        }
    }

    /**
     * Una linea ya marcada en duda, lista para pedirse: con que proyecto, como estaba antes por si no llega a
     * viajar, y la {@code version} con la que quedo su marca: si otra conversacion la vuelve a marcar despues, lo
     * que esta tenga que decir (salvo que salio) ya no se apunta.
     */
    private record Armed(UUID projectId, boolean inDoubtBefore, MaterialSyncStatus before, String beforeErrorCode, String beforeError,
                         Long version) {
    }

    /**
     * Pide las salidas de unas lineas, en orden, y apunta como fue cada una, todo dentro de
     * {@code app.stock.sync.deadline}: el almacen se llama en otro hilo, y este, que es el de la peticion (con su
     * usuario para la auditoria), espera y es el unico que escribe.
     *
     * <p><b>Una linea se marca en duda antes de pedirla</b> ({@link #arm}: FAILED con su proyecto, que es lo que
     * {@link #requireRemovable} no deja quitar), y el resultado sustituye la marca. Asi, pase lo que pase entre
     * medias (el plazo, el parte devuelto a borrador, el proceso que muere), una salida que pudo viajar nunca se
     * queda sin su linea. Lo que seguro no viajo no queda en duda: la linea sin proyecto todavia, la que no se
     * empezo al cumplirse el plazo y la que el circuito abierto no dejo salir siguen (o vuelven a) como estaban.</p>
     *
     * <p>La pasada para en la primera linea que el almacen no contesta. Con el almacen apagado no hace nada.</p>
     *
     * @param projects los proyectos ya buscados en esta pasada, por paquete: uno se busca una vez
     * @return false si el almacen no contesto, o no a tiempo, para alguna
     */
    private boolean converse(List<Pending> lines, Map<Long, Optional<UUID>> projects) {
        if (!stock.isEnabled() || lines.isEmpty()) {
            return true;
        }
        Duration deadline = this.deadline;
        long deadlineAt = System.nanoTime() + deadline.toNanos();
        for (Pending line : lines) {
            if (System.nanoTime() - deadlineAt >= 0) {
                return false;
            }
            UUID projectId = line.stockProjectId();
            if (projectId == null) {
                Optional<UUID> found = projects.get(line.executionPackageId());
                if (found == null) {
                    String code = PROJECT_PREFIX + line.executionPackageId();
                    CompletableFuture<Optional<UUID>> asked = CompletableFuture.supplyAsync(() -> stock.findProjectIdByCode(code), conversations);
                    if (!finished(asked, deadlineAt)) {
                        return false;
                    }
                    if (asked.isCompletedExceptionally()) {
                        // Es una lectura: no se pidio ninguna salida, y la linea sigue como estaba.
                        notAsked(line.lineId(), String.valueOf(asked.exceptionNow().getMessage()));
                        return false;
                    }
                    found = asked.resultNow();
                    projects.put(line.executionPackageId(), found);
                }
                if (found.isEmpty()) {
                    // Sin su proyecto no se pide: el cuerpo de la salida tiene que ser el mismo en cada reintento, y una
                    // salida sin proyecto repetida despues con el seria otra peticion con la misma clave (409 IDEM-001).
                    notAsked(line.lineId(), "mto-stock has no project %s%d yet: it is created from the execution package"
                            .formatted(PROJECT_PREFIX, line.executionPackageId()));
                    continue;
                }
                projectId = found.get();
            }
            Armed armed;
            try {
                UUID project = projectId;
                armed = transaction.execute(status -> arm(line, project));
            } catch (RuntimeException failure) {
                // Sin la marca en duda no se pide: la linea se queda como estaba y se sigue con las demas.
                LOGGER.warn("Material line {} could not be marked before asking mto-stock: {}", line.lineId(), failure.toString());
                continue;
            }
            if (armed == null) {
                continue;
            }
            CompletableFuture<Void> output = CompletableFuture.runAsync(() -> stock.output(line.materialId(), line.warehouseId(),
                    armed.projectId(), line.quantity(), line.reportCode(), line.notes(),
                    StockOrigin.ofReport(line.reportId(), line.reportCode()), IDEMPOTENCY_PREFIX + line.lineId()), conversations);
            if (!finished(output, deadlineAt)) {
                output.whenComplete((done, failure) -> LOGGER.info("mto-stock answered for material line {} after the deadline ({}): it stays "
                        + "FAILED and the retry settles it with its idempotency key", line.lineId(), failure == null ? "done" : failure.toString()));
                apply(line.lineId(), armed, MaterialSyncStatus.FAILED, null,
                        "mto-stock did not answer within %d ms (app.stock.sync.deadline); the output may have arrived".formatted(deadline.toMillis()));
                return false;
            }
            if (!output.isCompletedExceptionally()) {
                apply(line.lineId(), armed, MaterialSyncStatus.SYNCED, null, null);
                continue;
            }
            Throwable failure = output.exceptionNow();
            switch (failure) {
                case StockRejectedException rejected ->
                        apply(line.lineId(), armed, MaterialSyncStatus.REJECTED, rejected.getStockErrorCode(), rejected.getMessage());
                case StockNotCalledException notCalled -> {
                    // No llego a viajar: lo que no estaba en duda antes vuelve a como estaba, y se puede quitar.
                    if (armed.inDoubtBefore()) {
                        apply(line.lineId(), armed, MaterialSyncStatus.FAILED, null, notCalled.getMessage());
                    } else if (armed.before() == MaterialSyncStatus.REJECTED) {
                        apply(line.lineId(), armed, MaterialSyncStatus.REJECTED, armed.beforeErrorCode(), armed.beforeError());
                    } else {
                        apply(line.lineId(), armed, MaterialSyncStatus.PENDING, null, notCalled.getMessage());
                    }
                    return false;
                }
                case StockUnavailableException unavailable -> {
                    apply(line.lineId(), armed, MaterialSyncStatus.FAILED, null, unavailable.getMessage());
                    return false;
                }
                // Algo que no es del almacen: pudo viajar o no, asi que la linea sigue en duda, y se sigue con las demas.
                default -> LOGGER.warn("Material line {} could not be sent to mto-stock: {}", line.lineId(), failure.toString());
            }
        }
        return true;
    }

    /** Espera a que termine hasta el plazo. Lo que termino justo al cumplirse cuenta como terminado. */
    private static boolean finished(CompletableFuture<?> future, long deadlineAt) {
        try {
            future.get(Math.max(0, deadlineAt - System.nanoTime()), TimeUnit.NANOSECONDS);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        } catch (ExecutionException | TimeoutException | RuntimeException settledOrNot) {
            // Lo dice isDone.
        }
        return future.isDone();
    }

    /**
     * La marca en duda de una linea, con su parte bloqueado (quitar la linea o borrar el parte esperan aqui, y
     * despues ya no pueden). Devuelve null si ya no hay que pedirla: no esta, ya salio, o su parte volvio a
     * borrador sin que ella estuviera en duda. Toda salida de una linea lleva el mismo proyecto: el que ya tenga.
     */
    private Armed arm(Pending line, UUID projectId) {
        DailyReport report = reportRepository.findByIdForUpdate(line.reportId()).orElse(null);
        MaterialUsage usage = report == null ? null : repository.findById(line.lineId())
                .filter(candidate -> candidate.getReport().getId().equals(report.getId())).orElse(null);
        if (usage == null || usage.getStockStatus().isSynced()) {
            return null;
        }
        boolean inDoubt = inDoubt(usage);
        if (!report.getStatus().counts() && !inDoubt) {
            return null;
        }
        UUID armedProject = usage.getStockProjectId() == null ? projectId : usage.getStockProjectId();
        MaterialSyncStatus before = usage.getStockStatus();
        String beforeErrorCode = usage.getStockErrorCode();
        String beforeError = usage.getStockError();
        usage.setStockProjectId(armedProject);
        usage.setStockStatus(MaterialSyncStatus.FAILED);
        usage.setStockErrorCode(null);
        usage.setStockError("Asked to mto-stock; waiting for its answer");
        usage.setSyncedAt(null);
        MaterialUsage marked = repository.saveAndFlush(usage);
        // Cada marca sube la version, tambien la que no cambia nada (otra conversacion la acaba de marcar igual):
        // es lo que distingue una marca de la siguiente.
        entityManager.lock(marked, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        return new Armed(armedProject, inDoubt, before, beforeErrorCode, beforeError, marked.getVersion());
    }

    /** En duda: su salida se pidio (lleva su proyecto) y no se sabe como fue. FAILED sin proyecto nunca viajo. */
    static boolean inDoubt(MaterialUsage usage) {
        return usage.getStockStatus() == MaterialSyncStatus.FAILED && usage.getStockProjectId() != null;
    }

    /** Apunta como fue una linea. Un fallo de la base al apuntarlo no tira la pasada: la linea se queda en duda. */
    private void apply(UUID lineId, Armed armed, MaterialSyncStatus outcome, String errorCode, String error) {
        try {
            record(lineId, armed.version(), outcome, errorCode, error);
        } catch (RuntimeException failure) {
            LOGGER.warn("What mto-stock answered for material line {} could not be recorded ({}): {}", lineId, outcome, failure.toString());
        }
    }

    /** Una linea cuya salida no se llego a pedir: deja dicho por que, y si no estaba en duda queda PENDING (se puede quitar). */
    private void notAsked(UUID lineId, String reason) {
        try {
            transaction.executeWithoutResult(status -> repository.findById(lineId).ifPresent(usage -> {
                if (usage.getStockStatus().isSynced() || usage.getStockStatus() == MaterialSyncStatus.REJECTED) {
                    return;
                }
                if (!inDoubt(usage)) {
                    usage.setStockStatus(MaterialSyncStatus.PENDING);
                }
                usage.setStockError(reason.substring(0, Math.min(reason.length(), ERROR_LENGTH)));
                repository.saveAndFlush(usage);
            }));
        } catch (RuntimeException failure) {
            LOGGER.warn("Material line {} could not be noted as not asked: {}", lineId, failure.toString());
        }
    }

    /**
     * Solo se quita la linea que seguro no salio: la que no se llego a pedir y la que el almacen rechazo. La que
     * salio ya no se quita, y la que esta en duda tampoco: su salida pudo llegar, y solo su clave lo confirma.
     */
    static void requireRemovable(DailyReport report, MaterialUsage usage) {
        MaterialSyncStatus status = usage.getStockStatus();
        if (status.isSynced()) {
            throw new ReportRuleException("Daily report %s: that material already left the warehouse and cannot be removed"
                    .formatted(report.getCode()));
        }
        if (inDoubt(usage)) {
            throw new ReportRuleException(("Daily report %s: the warehouse did not answer for that material and it may have left; "
                    + "it is asked again automatically every few minutes until the warehouse says").formatted(report.getCode()));
        }
    }

    /**
     * Apunta como fue una linea, si sigue como la dejo la marca de esta conversacion ({@code armedVersion}). Que
     * salio se apunta siempre. Lo demas no, si otra conversacion la marco despues (el boton y la vuelta programada
     * a la vez): su salida puede estar en el aire, y bajarla de en duda la dejaria quitable. Dos que escriben a la
     * vez las separa el {@code @Version} de la linea: la segunda falla y no toca nada.
     */
    private void record(UUID lineId, Long armedVersion, MaterialSyncStatus outcome, String errorCode, String error) {
        transaction.executeWithoutResult(status -> repository.findById(lineId).ifPresent(usage -> {
            if (usage.getStockStatus().isSynced()) {
                // Otro intento ya la dejo hecha: lo hecho no se pisa con un fallo posterior.
                return;
            }
            if (!outcome.isSynced() && !Objects.equals(usage.getVersion(), armedVersion)) {
                LOGGER.info("Material line {} was asked again by another conversation: {} of this one is not recorded", lineId, outcome);
                return;
            }
            usage.setStockStatus(outcome);
            usage.setStockErrorCode(errorCode);
            usage.setStockError(error == null ? null : error.substring(0, Math.min(error.length(), ERROR_LENGTH)));
            usage.setSyncedAt(outcome.isSynced() ? clock.instant() : null);
            repository.saveAndFlush(usage);
        }));
    }

    /** El material tal como lo tiene el almacen; null si esta apagado o no contesta. Uno que no existe es un 400. */
    private StockMaterial lookUp(UUID materialId) {
        if (!stock.isEnabled()) {
            return null;
        }
        try {
            return stock.findMaterialById(materialId)
                    .orElseThrow(() -> new ValidationException("materialId: no material %s in mto-stock".formatted(materialId)));
        } catch (StockUnavailableException | StockRejectedException unanswered) {
            LOGGER.warn("Material {} could not be read from mto-stock; the line is recorded without its copy: {}", materialId,
                    unanswered.getMessage());
            return null;
        }
    }

    private static Pending pendingOf(DailyReport report, MaterialUsage usage) {
        return new Pending(report.getId(), usage.getId(), usage.getMaterialId(), usage.getWarehouseId(), usage.getQuantity(), usage.getNotes(), report.getCode(),
                report.getExecutionPackageId(), usage.getStockProjectId());
    }

    private MaterialUsage lineOf(UUID reportId, UUID lineId) {
        return repository.findById(lineId).filter(candidate -> candidate.getReport().getId().equals(reportId))
                .orElseThrow(() -> new NotFoundException("Material usage", lineId));
    }

    private DailyReport locked(UUID id) {
        return reportRepository.findByIdForUpdate(id).orElseThrow(() -> new NotFoundException("Daily report", id));
    }

    /** El parte bloqueado, dentro del ambito de quien escribe y en borrador: como toda escritura sobre un parte. */
    private DailyReport editable(UUID id) {
        DailyReport report = locked(id);
        scope.requireCanWrite(report.getTeam());
        ReportRules.editViolation(report.getStatus().name()).ifPresent(reason -> {
            throw new ReportRuleException("Daily report %s: %s".formatted(report.getCode(), reason));
        });
        return report;
    }

    /** Tocar las lineas de un parte sube su version, como sus personas y su avance. */
    private void touch(DailyReport report) {
        entityManager.lock(report, LockModeType.PESSIMISTIC_FORCE_INCREMENT);
        entityManager.flush();
    }

    static MaterialUsageResponse toResponse(MaterialUsage usage) {
        return new MaterialUsageResponse(usage.getId(), usage.getMaterialId(), usage.getMaterialCode(), usage.getMaterialName(),
                usage.getUnitOfMeasure(), usage.getWarehouseId(), usage.getQuantity(), usage.getNotes(), usage.getStockStatus(),
                usage.getStockErrorCode(), usage.getStockError(), usage.getSyncedAt(), usage.getVersion());
    }
}
