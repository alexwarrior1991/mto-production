package com.alejandro.mtoproduction.configuration.idempotency;

import com.alejandro.mtoproduction.application.service.IdempotencyPurgeService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Registra las properties de la idempotencia y, si esta encendida, su purga diaria.
 *
 * <p>Las properties se registran siempre porque el servicio que purga existe siempre (los tests lo llaman).
 * Encendida por defecto; los tests la apagan ({@code app.idempotency.purge.enabled=false}) para que ningun
 * hilo borre filas por su cuenta mientras corren.</p>
 */
@Configuration
@EnableConfigurationProperties(IdempotencyProperties.class)
public class IdempotencyPurgeConfiguration {

    @Configuration
    @EnableScheduling
    @ConditionalOnProperty(prefix = "app.idempotency.purge", name = "enabled", havingValue = "true", matchIfMissing = true)
    @RequiredArgsConstructor
    static class Scheduler {

        private static final Logger LOGGER = LoggerFactory.getLogger(Scheduler.class);

        private final IdempotencyPurgeService purgeService;

        @Scheduled(cron = "${app.idempotency.purge.cron:0 17 4 * * *}")
        public void purgeOldKeys() {
            try {
                int purged = purgeService.purge();
                if (purged > 0) {
                    LOGGER.info("Purged {} idempotency keys", purged);
                }
            } catch (RuntimeException exception) {
                // Manana vuelve a intentarse.
                LOGGER.error("The purge of the idempotency keys failed", exception);
            }
        }
    }
}
