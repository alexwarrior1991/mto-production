package com.alejandro.mtoproduction.configuration.stock;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

import java.time.Duration;

/**
 * {@code app.stock.*}: como se llega a mto-stock.
 *
 * @param enabled              con {@code false} el cliente es un NoOp y las lineas de material se quedan PENDING
 * @param baseUrl              la URL de mto-stock, sin el prefijo de su API
 * @param clientRegistrationId el registro de {@code spring.security.oauth2.client} de la cuenta de servicio
 * @param connectTimeout       cuanto se espera para abrir la conexion
 * @param readTimeout          el plazo de la respuesta ENTERA de una llamada (no de cada lectura del socket: un
 *                             almacen que contesta a cuentagotas tambien se corta), por debajo de los 15 s del gateway
 * @param circuitBreaker       umbrales del circuito que aisla a este servicio de un stock caido
 */
@Validated
@ConfigurationProperties(prefix = "app.stock")
public record StockProperties(boolean enabled, @NotBlank String baseUrl, @NotBlank String clientRegistrationId,
                              @NotNull Duration connectTimeout, @NotNull Duration readTimeout, CircuitBreaker circuitBreaker) {

    public StockProperties {
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(2) : connectTimeout;
        readTimeout = readTimeout == null ? Duration.ofSeconds(8) : readTimeout;
        requirePositive(connectTimeout, "app.stock.connect-timeout");
        requirePositive(readTimeout, "app.stock.read-timeout");
        if (circuitBreaker == null) {
            circuitBreaker = new CircuitBreaker(10, 5, 50, Duration.ofSeconds(30), Duration.ofSeconds(10));
        }
    }

    /** Un plazo a cero o negativo es, para el cliente HTTP, no tener plazo: mejor no arrancar. */
    private static void requirePositive(Duration value, String property) {
        if (value.isZero() || value.isNegative()) {
            throw new IllegalArgumentException(property + " must be a positive duration");
        }
    }

    /**
     * Los mismos umbrales, con los mismos nombres, que el circuito {@code stock} de mto-maintenance.
     *
     * @param slidingWindowSize       llamadas que se miran para calcular la tasa de fallo
     * @param minimumNumberOfCalls    por debajo de esto no se calcula la tasa (evita abrir por los dos primeros errores)
     * @param failureRateThreshold    porcentaje de fallos a partir del cual el circuito abre
     * @param waitDurationInOpenState tiempo que el circuito permanece abierto antes de probar de nuevo
     * @param timeout                 tiempo maximo de una llamada, con su token, antes de contarla como fallo
     */
    public record CircuitBreaker(int slidingWindowSize, int minimumNumberOfCalls, int failureRateThreshold,
                                 Duration waitDurationInOpenState, Duration timeout) {
    }
}
