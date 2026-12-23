package com.alejandro.mtoproduction.configuration.idempotency;

import org.springframework.boot.context.properties.ConfigurationProperties;

import java.time.Duration;

/**
 * Cuanto se recuerda una clave de idempotencia ({@code app.idempotency.*}).
 *
 * <p>La fila de una clave solo hace falta mientras su peticion pueda volver a llegar: un dispositivo que
 * estuvo sin cobertura y reintenta al recuperarla. Treinta dias sobran, y son los de {@code mto-stock}.
 * Pasado el plazo, un reintento es una peticion nueva. Un plazo vacio, cero o negativo se sustituye por el
 * de por defecto: olvidar una clave en el acto dejaria la cabecera sin lo que promete.</p>
 *
 * <p>El interruptor de la purga ({@code app.idempotency.purge.enabled}) y su horario
 * ({@code app.idempotency.purge.cron}) los leen {@code @ConditionalOnProperty} y {@code @Scheduled} en
 * {@link IdempotencyPurgeConfiguration}.</p>
 *
 * @param retention lo que se recuerda una clave, desde su primer uso (30 dias)
 */
@ConfigurationProperties(prefix = "app.idempotency")
public record IdempotencyProperties(Duration retention) {

    public static final Duration DEFAULT_RETENTION = Duration.ofDays(30);

    public IdempotencyProperties {
        retention = retention == null || retention.isZero() || retention.isNegative() ? DEFAULT_RETENTION : retention;
    }
}
