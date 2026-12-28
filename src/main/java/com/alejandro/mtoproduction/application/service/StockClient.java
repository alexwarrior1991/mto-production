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
     *
     * <p>{@code origin} es el parte del que viene la salida, con su id y su codigo: con el, Almacen enlaza el
     * movimiento a la ficha del parte. {@code externalReference} sigue llevando el codigo, como siempre. En
     * mto-stock el origen no cuenta en la huella de la clave, asi que repetir con el una salida que quedo en
     * duda antes de mandarlo devuelve lo ya hecho.</p>
     */
    void output(UUID materialId, UUID warehouseId, UUID projectId, BigDecimal quantity, String externalReference, String notes,
                StockOrigin origin, String idempotencyKey);

    /**
     * De donde viene una salida: aqui, siempre un parte diario ({@code PRODUCTION_REPORT} en mto-stock). El id y
     * el codigo van los dos o no hay origen: mto-stock rechaza uno a medias.
     */
    record StockOrigin(UUID id, String code) {

        /** El tipo con el que mto-stock conoce un parte de produccion. */
        public static final String PRODUCTION_REPORT = "PRODUCTION_REPORT";

        public StockOrigin {
            if (id == null || code == null || code.isBlank()) {
                throw new IllegalArgumentException("A stock origin needs both the id and the code of its daily report");
            }
        }

        public static StockOrigin ofReport(UUID reportId, String reportCode) {
            return new StockOrigin(reportId, reportCode);
        }
    }

    /** Lo que se copia de un material de mto-stock al apuntarlo en un parte. */
    record StockMaterial(UUID id, String code, String name, String unitOfMeasure, Boolean active) {
    }
}
