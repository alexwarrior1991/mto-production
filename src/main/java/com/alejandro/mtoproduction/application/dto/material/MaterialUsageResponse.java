package com.alejandro.mtoproduction.application.dto.material;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.MaterialSyncStatus;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.UUID;

/**
 * Una linea de material de un parte. {@code stockStatus} dice como fue su salida del almacen: {@code PENDING}
 * (aun no se ha pedido), {@code SYNCED}, {@code FAILED} (mto-stock no contesto; se reintenta con {@code /sync})
 * o {@code REJECTED} (dijo que no; {@code stockError} trae su motivo y {@code stockErrorCode} su codigo).
 */
public record MaterialUsageResponse(
        UUID id,
        UUID materialId,
        String materialCode,
        String materialName,
        String unitOfMeasure,
        UUID warehouseId,
        BigDecimal quantity,
        String notes,
        MaterialSyncStatus stockStatus,
        String stockErrorCode,
        String stockError,
        Instant syncedAt,
        Long version
) {
}
