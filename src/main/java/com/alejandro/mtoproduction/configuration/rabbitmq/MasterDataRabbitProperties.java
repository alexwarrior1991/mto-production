package com.alejandro.mtoproduction.configuration.rabbitmq;

import com.alejandro.mtoproduction.infrastructure.messaging.rabbitmq.MasterDataRabbitMqNames;
import jakarta.validation.constraints.NotBlank;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

/**
 * La topologia de lo que se escucha de los datos maestros de {@code mto-configuration}, configurable por entorno, como {@link ResourcesRabbitProperties}: los valores por
 * defecto son el contrato real y una cadena en blanco cuenta como no configurada. El interruptor del
 * consumidor ({@code listener-enabled}) lo lee el {@code @ConditionalOnProperty} de {@link RabbitMqConfiguration}.
 */
@Validated
@ConfigurationProperties(prefix = "app.rabbitmq.master-data")
public record MasterDataRabbitProperties(
        @NotBlank String exchange,
        @NotBlank String queue,
        @NotBlank String routingKey,
        @NotBlank String deadLetterExchange,
        @NotBlank String deadLetterQueue,
        @NotBlank String deadLetterRoutingKey
) {

    public MasterDataRabbitProperties {
        exchange = defaultIfBlank(exchange, MasterDataRabbitMqNames.MASTER_DATA_EXCHANGE);
        queue = defaultIfBlank(queue, MasterDataRabbitMqNames.PRODUCTION_MASTER_DATA_QUEUE);
        routingKey = defaultIfBlank(routingKey, MasterDataRabbitMqNames.MASTER_DATA_ROUTING_PATTERN);
        deadLetterExchange = defaultIfBlank(deadLetterExchange, MasterDataRabbitMqNames.PRODUCTION_MASTER_DATA_DEAD_LETTER_EXCHANGE);
        deadLetterQueue = defaultIfBlank(deadLetterQueue, MasterDataRabbitMqNames.PRODUCTION_MASTER_DATA_DEAD_LETTER_QUEUE);
        deadLetterRoutingKey = defaultIfBlank(deadLetterRoutingKey, MasterDataRabbitMqNames.PRODUCTION_MASTER_DATA_DEAD_LETTER_ROUTING_KEY);
    }

    private static String defaultIfBlank(String value, String fallback) {
        return value == null || value.isBlank() ? fallback : value;
    }
}
