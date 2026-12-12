package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.service.StockClient;
import com.alejandro.mtoproduction.application.service.StockSyncRetryService;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportStatus;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.MaterialSyncStatus;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.MaterialUsageRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.MaterialUsageRepository.LineRef;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.SessionAdvisoryLock;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.stereotype.Service;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

/**
 * Sin transaccion a proposito: cada linea se sincroniza como un {@code /sync}, con sus transacciones cortas y
 * la llamada al almacen entre ellas, y lo que pase con una no deshace lo de las demas.
 *
 * <p>La vuelta es una sola en todo el despliegue: corre bajo un cerrojo de aviso de sesion
 * ({@link SessionAdvisoryLock}, el de mto-maintenance), y la instancia que no lo consigue no hace nada esa vez.
 * Sin el, todas las replicas pedirian las mismas salidas a la vez: la clave de idempotencia impide el doble
 * efecto, pero stock recibiria la misma llamada una vez por replica.</p>
 */
@Service
@RequiredArgsConstructor
class StockSyncRetryServiceImpl implements StockSyncRetryService {

    private static final Logger LOGGER = LoggerFactory.getLogger(StockSyncRetryServiceImpl.class);

    /** Clave del cerrojo de aviso, propia de esta vuelta; cualquier otro trabajo usa otra. */
    static final long LOCK_KEY = AdvisoryLockKeys.of("mto-production:stock-sync-retry");

    /**
     * Lo que una linea y su parte tienen que llevar sin cambiar para que la vuelta la coja. Un parte recien
     * enviado tiene su propia pasada en marcha, y una linea que esa pasada corto por su plazo queda FAILED con su
     * llamada quiza aun en el aire (como mucho el timeout del circuito, 10 s). Si la vuelta la cogiera entre
     * medias, pediria la misma salida a la vez: stock la aplicaria una sola vez, pero es una llamada de mas. Un
     * minuto lo cubre; lo que se salta lo coge la vuelta siguiente.
     */
    static final Duration QUIET_PERIOD = Duration.ofMinutes(1);

    private final MaterialUsageRepository repository;
    private final MaterialUsageServiceImpl materialUsageService;
    private final StockClient stock;
    private final SessionAdvisoryLock lock;
    private final Clock clock;

    /**
     * La ultima linea intentada: la vuelta siguiente empieza despues de ella. Si una linea falla siempre (un 5xx
     * de stock con ese material), la vuelta para en ella, y sin turnos las de detras no se intentarian nunca.
     * Es de cada instancia: como la vuelta las recorre en circulo, ninguna se queda atras por cambiar de instancia.
     */
    private final AtomicReference<UUID> lastAttempted = new AtomicReference<>();

    @Override
    public int retryFailedLines() {
        return retryLinesUnchangedSince(clock.instant().minus(QUIET_PERIOD));
    }

    /** La vuelta, con su periodo de calma a la vista: los tests la llaman sin esperar un minuto. */
    int retryLinesUnchangedSince(Instant unchangedSince) {
        if (!stock.isEnabled()) {
            return 0;
        }
        int[] synced = {0};
        if (!lock.runIfFree(LOCK_KEY, () -> synced[0] = retryHoldingTheLock(unchangedSince))) {
            LOGGER.debug("Stock retry skipped: another instance is running it");
        }
        return synced[0];
    }

    private int retryHoldingTheLock(Instant unchangedSince) {
        List<LineRef> waiting = new ArrayList<>(repository.findRefsWaitingForStock(MaterialSyncStatus.PENDING, MaterialSyncStatus.FAILED,
                DailyReportStatus.DRAFT, unchangedSince));
        if (waiting.isEmpty()) {
            return 0;
        }
        waiting.sort(Comparator.comparing(LineRef::getId));
        int start = firstAfter(waiting, lastAttempted.get());
        // Un proyecto se busca una vez por vuelta, no una por linea que lo espera.
        Map<Long, Optional<UUID>> projects = new HashMap<>();
        int synced = 0;
        for (int offset = 0; offset < waiting.size(); offset++) {
            LineRef line = waiting.get((start + offset) % waiting.size());
            lastAttempted.set(line.getId());
            try {
                MaterialUsageServiceImpl.Retried retried = materialUsageService.retry(line.getReportId(), line.getId(), projects);
                if (retried.status() == MaterialSyncStatus.SYNCED) {
                    synced++;
                }
                if (!retried.answered()) {
                    // Stock sigue sin contestar: el resto fallaria igual. La vuelta siguiente sigue desde aqui.
                    LOGGER.info("mto-stock still does not answer; {} material line(s) wait until the next retry", waiting.size() - offset);
                    break;
                }
            } catch (RuntimeException other) {
                // Quitada o cambiada mientras tanto, o la base no contesto para ella: se sigue con las demas.
                LOGGER.warn("Material line {} of daily report {} could not be retried: {}", line.getId(), line.getReportId(), other.toString());
            }
        }
        if (synced > 0) {
            LOGGER.info("Stock retry: {} of {} waiting material line(s) left the warehouse", synced, waiting.size());
        }
        return synced;
    }

    /** La posicion de la primera linea despues de la ultima intentada, o 0 para empezar por el principio. */
    private static int firstAfter(List<LineRef> lines, UUID last) {
        if (last != null) {
            for (int index = 0; index < lines.size(); index++) {
                if (lines.get(index).getId().compareTo(last) > 0) {
                    return index;
                }
            }
        }
        return 0;
    }
}
