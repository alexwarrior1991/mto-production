package com.alejandro.mtoproduction.application.service;

import com.alejandro.mtoproduction.application.exception.StockRejectedException;
import com.alejandro.mtoproduction.application.exception.StockUnavailableException;

import java.math.BigDecimal;
import java.util.Optional;
import java.util.UUID;

/**
 * Frontera con mto-stock, la unica puerta. Los materiales y los almacenes viven alli; aqui se referencian por
 * su uuid y solo se pide una cosa: dar salida a lo que un parte dice que se gasto. Sin reservas.
 *
 * <p>Toda llamada puede fallar de dos maneras: {@link StockUnavailableException} si stock no respondio y
 * {@link StockRejectedException} si respondio que no.</p>
 */
public interface StockClient {

    /** Con {@code app.stock.enabled=false} no hay almacen: las lineas se quedan {@code PENDING}. */
    boolean isEnabled();

    Optional<StockMaterial> findMaterialById(UUID materialId);

    /** El proyecto de stock por su codigo; el de un paquete de ejecucion es {@code EP-<id>}. */
    Optional<UUID> findProjectIdByCode(String code);

    /**
     * Una salida directa. {@code idempotencyKey} viaja en la cabecera {@code Idempotency-Key}: con la misma clave
     * y el mismo cuerpo, stock devuelve lo que ya hizo en vez de sacar el material otra vez.
     */
    void output(UUID materialId, UUID warehouseId, UUID projectId, BigDecimal quantity, String externalReference, String notes,
                String idempotencyKey);

    /** Lo que se copia de un material de mto-stock al apuntarlo en un parte. */
    record StockMaterial(UUID id, String code, String name, String unitOfMeasure, Boolean active) {
    }
}
