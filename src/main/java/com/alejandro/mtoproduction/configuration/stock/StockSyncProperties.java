package com.alejandro.mtoproduction.configuration.stock;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Como habla con mto-stock el envio de un parte con varias lineas de material ({@code app.stock.sync.*}), con
 * el nombre que tiene en mto-maintenance. Existe aunque stock este apagado: con el cliente NoOp no se usa.
 *
 * @param deadline el plazo de toda la conversacion con el almacen de una peticion (enviar un parte, sincronizar
 *                 una linea): el proyecto del paquete y la salida de cada linea, una detras de otra. La linea que
 *                 no ha contestado al cumplirse queda FAILED (sin respuesta), las que no se llegaron a pedir
 *                 siguen PENDING, y la peticion responde sin esperar a un stock lento; la vuelta programada
 *                 ({@code app.stock.sync-retry}) las recoge. Por debajo del read-timeout del gateway (15 s), con
 *                 margen para las transacciones: si no, el gateway responde 504 con el parte ya enviado
 */
@ConfigurationProperties(prefix = "app.stock.sync")
public record StockSyncProperties(Duration deadline) {

    public StockSyncProperties {
        deadline = deadline == null ? Duration.ofSeconds(10) : deadline;
        if (deadline.isZero() || deadline.isNegative()) {
            throw new IllegalArgumentException("app.stock.sync.deadline must be a positive duration");
        }
    }
}
