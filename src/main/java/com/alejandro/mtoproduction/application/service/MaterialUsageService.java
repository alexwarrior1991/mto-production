package com.alejandro.mtoproduction.application.service;

import com.alejandro.mtoproduction.application.dto.material.MaterialUsageRequest;
import com.alejandro.mtoproduction.application.dto.material.MaterialUsageResponse;

import java.util.List;
import java.util.UUID;

/**
 * El material gastado en un parte y su salida de {@code mto-stock}. Se apunta en un borrador; al enviar el
 * parte cada linea es una salida del almacen, idempotente por su propia linea. Un fallo del almacen nunca
 * falla el parte: la linea queda {@code FAILED} o {@code REJECTED} y se reintenta con {@link #sync}.
 */
public interface MaterialUsageService {

    List<MaterialUsageResponse> findByReport(UUID reportId);

    MaterialUsageResponse add(UUID reportId, MaterialUsageRequest request);

    /** Apunta el material una sola vez por {@code idempotencyKey}: un reintento devuelve la linea que creo. */
    MaterialUsageResponse add(UUID reportId, MaterialUsageRequest request, String idempotencyKey);

    /** De un borrador, y solo si su material no ha salido ya del almacen. */
    void delete(UUID reportId, UUID lineId);

    /** Pide al almacen la salida de una linea de un parte enviado o aprobado que aun no la tiene. Nunca lanza por el almacen. */
    MaterialUsageResponse sync(UUID reportId, UUID lineId);

    /** Las salidas de todas las lineas pendientes de un parte recien enviado. Nunca lanza: lo que falle queda en su linea. */
    void syncReport(UUID reportId);
}
