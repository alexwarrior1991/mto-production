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
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Las lineas de material de un parte.
 *
 * <p><b>El almacen nunca se llama con una transaccion abierta.</b> Cada paso es su transaccion corta
 * ({@link TransactionTemplate}), y entre ellas va la llamada a mto-stock: leer lo que hay que sacar, pedir la
 * salida y apuntar como fue. La clave de idempotencia es la propia linea, asi que dos intentos a la vez, o
 * uno repetido tras perder la respuesta, no sacan el material dos veces. Por eso este servicio no es
 * {@code @Transactional}.</p>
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

    MaterialUsageServiceImpl(DailyReportRepository reportRepository, MaterialUsageRepository repository, ProductionScope scope,
                             StockClient stock, Clock clock, EntityManager entityManager, PlatformTransactionManager transactionManager) {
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
            output(pending);
        }
        return readOnly.execute(status -> toResponse(lineOf(reportId, lineId)));
    }

    @Override
    public void syncReport(UUID reportId) {
        List<Pending> pending;
        try {
            pending = readOnly.execute(status -> reportRepository.findById(reportId)
                    .filter(report -> report.getStatus().counts())
                    .map(report -> repository.findByReport(reportId).stream()
                            .filter(usage -> !usage.getStockStatus().isSynced())
                            .map(usage -> pendingOf(report, usage)).toList())
                    .orElse(List.of()));
        } catch (RuntimeException failure) {
            LOGGER.warn("The materials of daily report {} could not be read to send them to mto-stock: {}", reportId, failure.toString());
            return;
        }
        for (Pending line : pending == null ? List.<Pending>of() : pending) {
            try {
                if (!output(line)) {
                    // El almacen no contesta: las demas se quedan como estan y se sincronizan despues. Esperar a cada
                    // una pasaria del tiempo que el gateway da a la peticion que envio el parte.
                    LOGGER.warn("mto-stock did not answer for daily report {}: its remaining material lines wait", reportId);
                    break;
                }
            } catch (RuntimeException failure) {
                // Enviar el parte no falla por su material: la linea se queda como estaba y se sincroniza despues.
                LOGGER.warn("Material line {} of daily report {} could not be sent to mto-stock: {}", line.lineId(), reportId, failure.toString());
            }
        }
    }

    /**
     * Pide la salida de una linea y apunta como fue. Con el almacen apagado no hace nada: la linea sigue PENDING.
     *
     * @return false si el almacen no contesto: quien manda varias lineas para ahi, en vez de esperar a cada una
     */
    private boolean output(Pending line) {
        if (!stock.isEnabled()) {
            return true;
        }
        try {
            UUID projectId = line.stockProjectId() != null ? line.stockProjectId() : resolveProject(line);
            if (projectId == null) {
                // Sin su proyecto no se pide: el cuerpo de la salida tiene que ser el mismo en cada reintento, y una
                // salida sin proyecto repetida despues con el seria otra peticion con la misma clave (409 IDEM-001).
                record(line.lineId(), MaterialSyncStatus.FAILED, null, "mto-stock has no project %s%d yet: it is created from the execution package"
                        .formatted(PROJECT_PREFIX, line.executionPackageId()));
                return true;
            }
            stock.output(line.materialId(), line.warehouseId(), projectId, line.quantity(), line.reportCode(), line.notes(),
                    IDEMPOTENCY_PREFIX + line.lineId());
            record(line.lineId(), MaterialSyncStatus.SYNCED, null, null);
            return true;
        } catch (StockRejectedException rejected) {
            record(line.lineId(), MaterialSyncStatus.REJECTED, rejected.getStockErrorCode(), rejected.getMessage());
            return true;
        } catch (StockUnavailableException unavailable) {
            record(line.lineId(), MaterialSyncStatus.FAILED, null, unavailable.getMessage());
            return false;
        }
    }

    /**
     * El proyecto de mto-stock del paquete del parte ({@code EP-<id>}), guardado en la linea en cuanto se
     * encuentra y antes de pedir la salida: toda salida de una linea lleva el mismo proyecto. Null si el almacen
     * aun no lo tiene (lo crea al recibir el paquete): esa linea espera.
     */
    private UUID resolveProject(Pending line) {
        Optional<UUID> project = stock.findProjectIdByCode(PROJECT_PREFIX + line.executionPackageId());
        project.ifPresent(id -> transaction.executeWithoutResult(status -> repository.findById(line.lineId()).ifPresent(usage -> {
            if (usage.getStockProjectId() == null) {
                usage.setStockProjectId(id);
                repository.saveAndFlush(usage);
            }
        })));
        return project.orElse(null);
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
