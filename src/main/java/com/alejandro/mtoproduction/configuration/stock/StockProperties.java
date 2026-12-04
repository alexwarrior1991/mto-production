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
 * @param readTimeout          cuanto se espera la respuesta: por debajo de los 15 s del gateway
 */
@Validated
@ConfigurationProperties(prefix = "app.stock")
public record StockProperties(boolean enabled, @NotBlank String baseUrl, @NotBlank String clientRegistrationId,
                              @NotNull Duration connectTimeout, @NotNull Duration readTimeout) {

    public StockProperties {
        connectTimeout = connectTimeout == null ? Duration.ofSeconds(2) : connectTimeout;
        readTimeout = readTimeout == null ? Duration.ofSeconds(8) : readTimeout;
    }
}
