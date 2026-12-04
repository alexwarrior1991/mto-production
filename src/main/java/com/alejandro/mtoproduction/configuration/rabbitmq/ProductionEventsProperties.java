package com.alejandro.mtoproduction.configuration.rabbitmq;

import com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq.ProductionRabbitMqNames;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * Name of the exchange this service publishes its own events to, configurable per environment.
 *
 * <p>Como {@link ResourcesRabbitProperties}: el valor por defecto es el contrato
 * ({@code mto.production.exchange}), y una cadena en blanco cuenta como no configurada en vez de
 * arrancar contra un exchange llamado {@code ""}. Solo el exchange: las claves de enrutado salen de
 * {@link ProductionRabbitMqNames} y la cola es de quien la consume.</p>
 */
@Validated
@ConfigurationProperties(prefix = "app.rabbitmq.events")
public record ProductionEventsProperties(@NotBlank String exchange) {

    public ProductionEventsProperties {
        exchange = exchange == null || exchange.isBlank() ? ProductionRabbitMqNames.PRODUCTION_EXCHANGE : exchange;
    }
}
