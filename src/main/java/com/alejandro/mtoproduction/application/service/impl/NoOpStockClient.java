package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.service.StockClient;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * El almacen apagado ({@code app.stock.enabled=false}, lo que usan los tests): no se pregunta ni se saca
 * nada. Las lineas de material se apuntan sin la copia del material y se quedan {@code PENDING}.
 */
@Service
@ConditionalOnProperty(prefix = "app.stock", name = "enabled", havingValue = "false")
class NoOpStockClient implements StockClient {

    @Override
    public boolean isEnabled() {
        return false;
    }

    @Override
    public Optional<StockMaterial> findMaterialById(UUID materialId) {
        return Optional.empty();
    }

    @Override
    public Optional<UUID> findProjectIdByCode(String code) {
        return Optional.empty();
    }

    @Override
    public void output(UUID materialId, UUID warehouseId, UUID projectId, BigDecimal quantity, String externalReference, String notes,
                       StockOrigin origin, String idempotencyKey) {
        throw new IllegalStateException("mto-stock is disabled: there is no output to make");
    }
}
