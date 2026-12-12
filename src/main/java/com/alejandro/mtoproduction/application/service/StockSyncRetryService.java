package com.alejandro.mtoproduction.application.service;

/**
 * Reintento automatico de las lineas de material de partes enviados o aprobados que aun no han salido del
 * almacen: las que mto-stock no llego a contestar ({@code FAILED}) y las que no se llegaron a pedir
 * ({@code PENDING}) porque la pasada del envio paro antes, por una linea sin respuesta o por su plazo.
 *
 * <p>Antes esperaban a que alguien pulsara sincronizar. mto-stock solo recuerda una clave de idempotencia
 * durante un plazo (30 dias): pasado, repetir una salida sin respuesta ya no la reconoceria y la aplicaria otra
 * vez. Reintentando solas, se resuelven en minutos. Cada salida va con la clave de su linea y el mismo cuerpo
 * de siempre: repetirla nunca saca el material dos veces.</p>
 *
 * <p>Las {@code REJECTED} no: el almacen dijo que no, y repetir lo mismo daria lo mismo hasta que alguien
 * cambie algo.</p>
 */
public interface StockSyncRetryService {

    /**
     * Una vuelta: pide la salida de esas lineas, por turnos entre vueltas, y para en la primera a la que stock
     * sigue sin contestar. Una sola a la vez en todo el despliegue; la instancia que no consigue el cerrojo no
     * hace nada.
     *
     * @return cuantas han salido del almacen
     */
    int retryFailedLines();
}
