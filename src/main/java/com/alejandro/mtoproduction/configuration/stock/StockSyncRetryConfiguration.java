package com.alejandro.mtoproduction.configuration.stock;

import com.alejandro.mtoproduction.application.service.StockSyncRetryService;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;
import org.springframework.scheduling.annotation.Scheduled;

/**
 * Reintenta cada {@code app.stock.sync-retry.interval} (5 minutos) las lineas de material de partes enviados o
 * aprobados que aun no han salido del almacen, como la vuelta de mto-maintenance.
 *
 * <p>Es lo que hace que una salida sin respuesta se resuelva sola, y mientras mto-stock todavia recuerda su
 * clave de idempotencia ({@code app.idempotency.retention} alli, 30 dias). Con {@code app.stock.enabled=false}
 * no hay a quien reintentar y no existe; los tests la apagan, y prueban el reintento llamandolo.
 * {@code app.stock.sync-retry.enabled=false} la apaga con stock encendido, y entonces esas lineas esperan a que
 * alguien las sincronice a mano.</p>
 *
 * <p>Con varias instancias la programacion salta en todas, pero la vuelta corre en una sola: la que consigue el
 * cerrojo de aviso de sesion de {@code StockSyncRetryServiceImpl}; las demas no hacen nada esa vez.</p>
 */
@Configuration
@EnableScheduling
@ConditionalOnProperty(prefix = "app.stock", name = {"enabled", "sync-retry.enabled"}, havingValue = "true", matchIfMissing = true)
@RequiredArgsConstructor
public class StockSyncRetryConfiguration {

    private static final Logger LOGGER = LoggerFactory.getLogger(StockSyncRetryConfiguration.class);

    private final StockSyncRetryService stockSyncRetryService;

    @Scheduled(fixedDelayString = "${app.stock.sync-retry.interval:PT5M}", initialDelayString = "${app.stock.sync-retry.initial-delay:PT1M}")
    public void retryFailedLines() {
        try {
            stockSyncRetryService.retryFailedLines();
        } catch (RuntimeException exception) {
            // La vuelta siguiente lo intenta otra vez; lo ya sincronizado en esta esta confirmado.
            LOGGER.error("The retry of the material lines waiting for mto-stock failed", exception);
        }
    }
}
