package com.alejandro.mtoproduction.configuration.rabbitmq;

import com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq.ResourcesSourceRabbitMqNames;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * La topologia de lo que se escucha de {@code mto-resources}, configurable por entorno.
 *
 * <p>Los valores por defecto son el contrato real, y una cadena en blanco cuenta como no configurada
 * en vez de arrancar contra un exchange llamado {@code ""}, como en los consumidores de datos maestros
 * de los hermanos. El interruptor del consumidor ({@code listener-enabled}) no esta aqui: lo lee el
 * {@code @ConditionalOnProperty} de {@link RabbitMqConfiguration}, que es quien decide si el bean
 * existe.</p>
 */
@Validated
@ConfigurationProperties(prefix = "app.rabbitmq.resources")
public record ResourcesRabbitProperties(
        @NotBlank String exchange,
        @NotBlank String queue,
        @NotBlank String routingKey,
        @NotBlank String vehicleRoutingKey,
        @NotBlank String deadLetterExchange,
        @NotBlank String deadLetterQueue,
        @NotBlank String deadLetterRoutingKey
) {

    public ResourcesRabbitProperties {
        exchange = defaultIfBlank(exchange, ResourcesSourceRabbitMqNames.RESOURCES_EXCHANGE);
        queue = defaultIfBlank(queue, ResourcesSourceRabbitMqNames.PRODUCTION_RESOURCES_QUEUE);
        routingKey = defaultIfBlank(routingKey, ResourcesSourceRabbitMqNames.RESOURCES_TEAM_ROUTING_PATTERN);
        vehicleRoutingKey = defaultIfBlank(vehicleRoutingKey, ResourcesSourceRabbitMqNames.RESOURCES_VEHICLE_ROUTING_PATTERN);
        deadLetterExchange = defaultIfBlank(deadLetterExchange, ResourcesSourceRabbitMqNames.PRODUCTION_RESOURCES_DEAD_LETTER_EXCHANGE);
        deadLetterQueue = defaultIfBlank(deadLetterQueue, ResourcesSourceRabbitMqNames.PRODUCTION_RESOURCES_DEAD_LETTER_QUEUE);
        deadLetterRoutingKey = defaultIfBlank(deadLetterRoutingKey, ResourcesSourceRabbitMqNames.PRODUCTION_RESOURCES_DEAD_LETTER_ROUTING_KEY);
    }

    private static String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
