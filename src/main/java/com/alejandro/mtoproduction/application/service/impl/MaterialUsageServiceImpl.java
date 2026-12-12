package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.material.MaterialUsageRequest;
import com.alejandro.mtoproduction.application.dto.material.MaterialUsageResponse;
import com.alejandro.mtoproduction.application.exception.NotFoundException;
import com.alejandro.mtoproduction.application.exception.ReportRuleException;
import com.alejandro.mtoproduction.application.exception.StockRejectedException;
import com.alejandro.mtoproduction.application.exception.StockUnavailableException;
import com.alejandro.mtoproduction.application.exception.ValidationException;
import com.alejandro.mtoproduction.application.service.MaterialUsageService;
import com.alejandro.mtoproduction.application.service.StockClient;
import com.alejandro.mtoproduction.application.service.StockClient.StockMaterial;
import com.alejandro.mtoproduction.configuration.stock.StockSyncProperties;
import com.alejandro.mtoproduction.domain.model.ReportRules;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReport;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.MaterialSyncStatus;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.MaterialUsage;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.DailyReportRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.MaterialUsageRepository;
import jakarta.persistence.EntityManager;
import jakarta.persistence.LockModeType;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.Duration;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.BlockingQueue;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.LinkedBlockingQueue;
import java.util.concurrent.TimeUnit;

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
 * conversacion corre en otro hilo ({@link Conversation}) y el de la peticion la espera hasta ahi. Lo que se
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
    /** Un hilo virtual por conversacion con el almacen: quien la espera puede dejar de esperarla. */
    private final ExecutorService conversations = Executors.newThreadPerTaskExecutor(Thread.ofVirtual().name("stock-sync-", 0).factory());
    private volatile Duration deadline;

    MaterialUsageServiceImpl(DailyReportRepository reportRepository, MaterialUsageRepository repository, ProductionScope scope,
                             StockClient stock, Clock clock, EntityManager entityManager, PlatformTransactionManager transactionManager,
                             StockSyncProperties syncProperties) {
        this.deadline = syncProperties.deadline();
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
    private record Pending(UUID lineId, UUID materialId, UUID warehouseId, BigDecimal quantity, String notes, String reportCode,
                           Long executionPackageId, UUID stockProjectId) {
    }

    @Override
    public List<MaterialUsageResponse> findByReport(UUID reportId) {
        return readOnly.execute(status -> repository.findByReport(reportId).stream().map(MaterialUsageServiceImpl::toResponse).toList());
    }

    @Override
    public MaterialUsageResponse add(UUID reportId, MaterialUsageRequest request) {
        // La copia del material se pide antes de abrir la transaccion. Si el almacen no contesta, la linea se
        // apunta sin ella: lo que importa son los ids, y el nombre lo pintan las pantallas.
        StockMaterial material = lookUp(request.materialId());
        return transaction.execute(status -> {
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
            converse(List.of(pending));
        }
        return readOnly.execute(status -> toResponse(lineOf(reportId, lineId)));
    }

    /** Como quedo una linea tras reintentarla, y si el almacen contesto (si no, la vuelta para ahi). */
    record Retried(MaterialSyncStatus status, boolean answered) {
    }

    /**
     * La salida de una linea para la vuelta programada ({@link StockSyncRetryServiceImpl}): como {@link #sync},
     * sin ambito (no hay persona detras) y solo si la linea sigue esperando en un parte enviado o aprobado.
     */
    Retried retry(UUID reportId, UUID lineId) {
        Pending pending = transaction.execute(status -> {
            DailyReport report = locked(reportId);
            MaterialUsage usage = lineOf(reportId, lineId);
            MaterialSyncStatus stockStatus = usage.getStockStatus();
            boolean waiting = stockStatus == MaterialSyncStatus.PENDING || stockStatus == MaterialSyncStatus.FAILED;
            return report.getStatus().counts() && waiting ? pendingOf(report, usage) : null;
        });
        boolean answered = pending == null || converse(List.of(pending));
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
            if (pending != null && !converse(pending)) {
                // El almacen no contesta, o no a tiempo: las demas se quedan como estan y las recoge la vuelta
                // programada. Esperar a cada una pasaria del tiempo que el gateway da a la peticion que envio el parte.
                LOGGER.warn("mto-stock did not answer in time for daily report {}: its remaining material lines wait", reportId);
            }
        } catch (RuntimeException failure) {
            // Enviar el parte no falla por su material: las lineas se quedan como estaban y se sincronizan despues.
            LOGGER.warn("The materials of daily report {} could not be sent to mto-stock: {}", reportId, failure.toString());
        }
    }

    /** Lo que la conversacion con el almacen le cuenta al hilo que la espera, que es el unico que escribe en la base. */
    private sealed interface Step permits Resolved, Outcome, Done {
    }

    /** El proyecto del paquete, encontrado: se guarda en la linea. */
    private record Resolved(UUID lineId, UUID projectId) implements Step {
    }

    /** Como fue la salida de una linea. {@code answered} es false si el almacen no contesto: la pasada para ahi. */
    private record Outcome(UUID lineId, MaterialSyncStatus status, String errorCode, String error, boolean answered) implements Step {
    }

    /** La conversacion termino: no habra mas pasos. */
    private record Done() implements Step {
    }

    /**
     * La conversacion con el almacen de unas lineas, una detras de otra, en su propio hilo virtual y sin tocar la
     * base: lo que averigua lo deja en {@code steps}. Quien la espera puede dejar de hacerlo ({@link #cancel}):
     * entonces no empieza otra linea, y la que estaba en el aire termina sin que nadie apunte su respuesta.
     */
    private final class Conversation {

        final BlockingQueue<Step> steps = new LinkedBlockingQueue<>();
        private boolean cancelled;
        private Pending inFlight;

        void run(List<Pending> lines) {
            try {
                for (Pending line : lines) {
                    synchronized (this) {
                        if (cancelled) {
                            return;
                        }
                        inFlight = line;
                    }
                    Outcome outcome = null;
                    try {
                        outcome = output(line);
                    } catch (RuntimeException failure) {
                        // Algo que no es del almacen: la linea se queda como estaba y se sigue con las demas.
                        LOGGER.warn("Material line {} could not be sent to mto-stock: {}", line.lineId(), failure.toString());
                    }
                    synchronized (this) {
                        inFlight = null;
                        if (cancelled) {
                            LOGGER.info("mto-stock answered for material line {} after the deadline ({}): it stays FAILED and the retry settles it "
                                    + "with its idempotency key", line.lineId(), outcome == null ? "error" : outcome.status());
                            return;
                        }
                        if (outcome != null) {
                            steps.add(outcome);
                        }
                    }
                    if (outcome != null && !outcome.answered()) {
                        return;
                    }
                }
            } finally {
                steps.add(new Done());
            }
        }

        /** Pide la salida de una linea. Con su proyecto por resolver, lo busca antes y lo cuenta para que se guarde. */
        private Outcome output(Pending line) {
            try {
                UUID projectId = line.stockProjectId();
                if (projectId == null) {
                    projectId = stock.findProjectIdByCode(PROJECT_PREFIX + line.executionPackageId()).orElse(null);
                    if (projectId == null) {
                        // Sin su proyecto no se pide: el cuerpo de la salida tiene que ser el mismo en cada reintento, y una
                        // salida sin proyecto repetida despues con el seria otra peticion con la misma clave (409 IDEM-001).
                        return new Outcome(line.lineId(), MaterialSyncStatus.FAILED, null,
                                "mto-stock has no project %s%d yet: it is created from the execution package"
                                        .formatted(PROJECT_PREFIX, line.executionPackageId()), true);
                    }
                    steps.add(new Resolved(line.lineId(), projectId));
                }
                stock.output(line.materialId(), line.warehouseId(), projectId, line.quantity(), line.reportCode(), line.notes(),
                        IDEMPOTENCY_PREFIX + line.lineId());
                return new Outcome(line.lineId(), MaterialSyncStatus.SYNCED, null, null, true);
            } catch (StockRejectedException rejected) {
                return new Outcome(line.lineId(), MaterialSyncStatus.REJECTED, rejected.getStockErrorCode(), rejected.getMessage(), true);
            } catch (StockUnavailableException unavailable) {
                return new Outcome(line.lineId(), MaterialSyncStatus.FAILED, null, unavailable.getMessage(), false);
            }
        }

        /** Deja de esperar: no se empieza otra linea. Devuelve la que estaba en el aire, o null. */
        synchronized Pending cancel() {
            cancelled = true;
            return inFlight;
        }
    }

    /**
     * Pide las salidas de unas lineas, en orden, y apunta como fue cada una, todo dentro de
     * {@code app.stock.sync.deadline}: el almacen se llama en otro hilo, y este, que es el de la peticion (con su
     * usuario para la auditoria), solo espera y escribe. La pasada para en la primera linea que el almacen no
     * contesta. Cumplido el plazo, la linea que estaba en el aire queda FAILED (sin respuesta: su salida pudo
     * llegar, y solo su clave lo confirma) y las que no se llegaron a pedir siguen como estaban. Con el almacen
     * apagado no hace nada: las lineas siguen PENDING.
     *
     * @return false si el almacen no contesto, o no a tiempo, para alguna
     */
    private boolean converse(List<Pending> lines) {
        if (!stock.isEnabled() || lines.isEmpty()) {
            return true;
        }
        Duration deadline = this.deadline;
        Conversation conversation = new Conversation();
        conversations.execute(() -> conversation.run(lines));
        long deadlineAt = System.nanoTime() + deadline.toNanos();
        boolean answered = true;
        while (true) {
            Step step = null;
            try {
                step = conversation.steps.poll(deadlineAt - System.nanoTime(), TimeUnit.NANOSECONDS);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
            }
            if (step == null) {
                Pending cut = conversation.cancel();
                // Lo que la conversacion dejo dicho justo antes de cortarla.
                for (Step late = conversation.steps.poll(); late != null; late = conversation.steps.poll()) {
                    answered &= apply(late);
                }
                if (cut != null) {
                    apply(new Outcome(cut.lineId(), MaterialSyncStatus.FAILED, null,
                            "mto-stock did not answer within %d ms (app.stock.sync.deadline); the output may have arrived"
                                    .formatted(deadline.toMillis()), false));
                }
                return false;
            }
            if (step instanceof Done) {
                return answered;
            }
            answered &= apply(step);
        }
    }

    /** Apunta un paso de la conversacion. Un fallo de la base al apuntarlo no tira la pasada: la linea se queda como estaba. */
    private boolean apply(Step step) {
        try {
            switch (step) {
                case Resolved resolved -> saveProject(resolved.lineId(), resolved.projectId());
                case Outcome outcome -> record(outcome.lineId(), outcome.status(), outcome.errorCode(), outcome.error());
                case Done done -> {
                }
            }
        } catch (RuntimeException failure) {
            LOGGER.warn("What mto-stock answered could not be recorded ({}): {}", step, failure.toString());
        }
        return !(step instanceof Outcome outcome) || outcome.answered();
    }

    /**
     * El proyecto de mto-stock del paquete del parte ({@code EP-<id>}), guardado en la linea en cuanto se
     * encuentra: toda salida de una linea lleva el mismo proyecto.
     */
    private void saveProject(UUID lineId, UUID projectId) {
        transaction.executeWithoutResult(status -> repository.findById(lineId).ifPresent(usage -> {
            if (usage.getStockProjectId() == null) {
                usage.setStockProjectId(projectId);
                repository.saveAndFlush(usage);
            }
        }));
    }

    /**
     * Solo se quita la linea que seguro no salio: la que aun no se pidio y la que el almacen rechazo. La que salio
     * ya no se quita, y la que se quedo sin respuesta tampoco: su salida pudo llegar, y solo su clave lo confirma.
     */
    static void requireRemovable(DailyReport report, MaterialUsage usage) {
        MaterialSyncStatus status = usage.getStockStatus();
        if (status.isSynced()) {
            throw new ReportRuleException("Daily report %s: that material already left the warehouse and cannot be removed"
                    .formatted(report.getCode()));
        }
        if (status == MaterialSyncStatus.FAILED) {
            throw new ReportRuleException(("Daily report %s: the warehouse did not answer for that material and it may have left; "
                    + "it is settled when the report is submitted again").formatted(report.getCode()));
        }
    }

    private void record(UUID lineId, MaterialSyncStatus outcome, String errorCode, String error) {
        transaction.executeWithoutResult(status -> repository.findById(lineId).ifPresent(usage -> {
            if (usage.getStockStatus().isSynced()) {
                // Otro intento ya la dejo hecha: lo hecho no se pisa con un fallo posterior.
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
        return new Pending(usage.getId(), usage.getMaterialId(), usage.getWarehouseId(), usage.getQuantity(), usage.getNotes(), report.getCode(),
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
