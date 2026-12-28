package com.alejandro.mtoproduction.infrastructure.stock;

import com.alejandro.mtoproduction.application.exception.StockNotCalledException;
import com.alejandro.mtoproduction.application.exception.StockRejectedException;
import com.alejandro.mtoproduction.application.exception.StockUnavailableException;
import com.alejandro.mtoproduction.application.service.StockClient;
import io.github.resilience4j.circuitbreaker.CallNotPermittedException;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.cloud.client.circuitbreaker.CircuitBreaker;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.security.oauth2.core.OAuth2AuthorizationException;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientResponseException;

import java.math.BigDecimal;
import java.net.ConnectException;
import java.net.UnknownHostException;
import java.net.http.HttpConnectTimeoutException;
import java.nio.channels.UnresolvedAddressException;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

/**
 * Cliente de mto-stock sobre su API REST ({@code /api/v1/inventory}), una copia reducida del de
 * mto-maintenance: leer un material, buscar el proyecto de un paquete y dar una salida. Lo que se lee es un
 * subconjunto de sus DTO, para que un campo nuevo alla no rompa nada aqui.
 *
 * <p>Un fallo llega de una de dos maneras. Si stock respondio que no -sin existencias, un material o un
 * almacen retirado- es {@link StockRejectedException}, con su codigo y su mensaje. Todo lo demas -red, tiempo
 * agotado, 5xx, la cuenta de servicio rechazada, el circuito abierto- es {@link StockUnavailableException}
 * (con el circuito abierto, {@link StockNotCalledException}: ni se llamo).</p>
 *
 * <p>Toda llamada pasa por el circuito {@code stock}, que solo cuenta las caidas: un rechazo no lo abre.</p>
 */
public class RestClientStockClient implements StockClient {

    private static final Logger LOGGER = LoggerFactory.getLogger(RestClientStockClient.class);

    /** Los 4xx que no son un rechazo de lo pedido: 401 y 403 hablan de la cuenta de servicio, y 408 y 429 son transitorios. */
    private static final Set<Integer> NOT_REJECTIONS = Set.of(401, 403, 408, 429);

    static final String MATERIALS = "/api/v1/inventory/materials";
    static final String PROJECTS = "/api/v1/inventory/projects";
    static final String OUTPUTS = "/api/v1/inventory/movements/outputs";
    static final String IDEMPOTENCY_KEY = "Idempotency-Key";

    private final RestClient restClient;
    private final CircuitBreaker circuitBreaker;

    public RestClientStockClient(RestClient restClient, CircuitBreaker circuitBreaker) {
        this.restClient = restClient;
        this.circuitBreaker = circuitBreaker;
    }

    @Override
    public boolean isEnabled() {
        return true;
    }

    @Override
    public Optional<StockMaterial> findMaterialById(UUID materialId) {
        return call("find material " + materialId, () -> {
            try {
                MaterialPayload payload = restClient.get().uri(MATERIALS + "/{id}", materialId).retrieve().body(MaterialPayload.class);
                return Optional.ofNullable(payload).map(MaterialPayload::toMaterial);
            } catch (HttpClientErrorException.NotFound notFound) {
                return Optional.empty();
            }
        });
    }

    @Override
    public Optional<UUID> findProjectIdByCode(String code) {
        // La lista de proyectos de stock no filtra por codigo exacto: busca el texto en el codigo o el nombre.
        // Se pide ordenada por codigo, para que EP-6 venga antes que EP-60, y la coincidencia exacta se elige aqui.
        return call("find project " + code, () -> {
            PagePayload<ProjectPayload> page = restClient.get()
                    .uri(uriBuilder -> uriBuilder.path(PROJECTS).queryParam("search", code).queryParam("size", 200)
                            .queryParam("sort", "code,asc").build())
                    .retrieve()
                    .body(new ParameterizedTypeReference<>() {
                    });
            return page == null || page.content() == null ? Optional.<UUID>empty() : page.content().stream()
                    .filter(project -> code.equalsIgnoreCase(project.code()))
                    .map(ProjectPayload::id)
                    .findFirst();
        });
    }

    /**
     * El cuerpo no lleva {@code occurredAt}: stock la pone al recibir la salida, y una hora de este lado
     * cambiaria de un intento a otro. Con la clave, stock solo reconoce un reintento si el cuerpo es el mismo;
     * si no, responde 409 {@code IDEM-001}. Lo que va a {@code null} no viaja.
     *
     * <p>{@code origin} viaja como {@code {type, id, code}}, con el tipo {@code PRODUCTION_REPORT}: es lo unico
     * del cuerpo que mto-stock deja fuera de esa huella, asi que anadirlo no convierte en 409 el reintento de
     * una salida que se pidio sin el. Un mto-stock anterior ignora la clave.</p>
     */
    @Override
    public void output(UUID materialId, UUID warehouseId, UUID projectId, BigDecimal quantity, String externalReference, String notes,
                       StockOrigin origin, String idempotencyKey) {
        call("output " + quantity + " of " + materialId, () -> {
            Map<String, Object> body = new HashMap<>();
            body.put("materialId", materialId);
            body.put("warehouseId", warehouseId);
            body.put("quantity", quantity);
            if (projectId != null) {
                body.put("projectId", projectId);
            }
            if (externalReference != null) {
                body.put("externalReference", externalReference);
            }
            if (notes != null) {
                body.put("notes", notes);
            }
            if (origin != null) {
                Map<String, Object> from = new LinkedHashMap<>();
                from.put("type", StockOrigin.PRODUCTION_REPORT);
                from.put("id", origin.id());
                from.put("code", origin.code());
                body.put("origin", from);
            }
            restClient.post().uri(OUTPUTS).headers(headers -> {
                if (idempotencyKey != null) {
                    headers.set(IDEMPOTENCY_KEY, idempotencyKey);
                }
            }).body(body).retrieve().toBodilessEntity();
            return null;
        });
    }

    /** Si el fallo es un rechazo de stock y no una caida: una respuesta 4xx salvo 401, 403, 408 y 429. */
    public static boolean isRejection(Throwable throwable) {
        if (!(throwable instanceof RestClientResponseException response)) {
            return false;
        }
        int status = response.getStatusCode().value();
        return status >= 400 && status < 500 && !NOT_REJECTIONS.contains(status);
    }

    private <T> T call(String operation, Supplier<T> action) {
        try {
            return circuitBreaker.run(action, throwable -> {
                throw translate(operation, throwable);
            });
        } catch (StockUnavailableException | StockRejectedException exception) {
            throw exception;
        } catch (RuntimeException exception) {
            throw translate(operation, exception);
        }
    }

    private static RuntimeException translate(String operation, Throwable throwable) {
        if (throwable instanceof StockUnavailableException || throwable instanceof StockRejectedException) {
            return (RuntimeException) throwable;
        }
        if (throwable instanceof RestClientResponseException response) {
            int status = response.getStatusCode().value();
            String body = response.getResponseBodyAsString();
            if (isRejection(response)) {
                ErrorPayload error = errorOf(response);
                String code = error == null ? null : error.errorCode();
                String reason = error == null || error.message() == null || error.message().isBlank() ? body : error.message();
                LOGGER.warn("mto-stock rejected '{}' with {} {}: {}", operation, status, code, reason);
                return new StockRejectedException(reason == null || reason.isBlank() ? "mto-stock answered " + status : reason, status, code,
                        response);
            }
            LOGGER.warn("mto-stock failed '{}': status={}, body={}", operation, status, body);
            return new StockUnavailableException("mto-stock answered " + status + " to '" + operation + "'", response);
        }
        if (throwable instanceof CallNotPermittedException) {
            LOGGER.warn("mto-stock call '{}' not made: the circuit is open", operation);
            return new StockNotCalledException("mto-stock was not called for '" + operation + "': its circuit is open", throwable);
        }
        if (neverLeft(throwable)) {
            LOGGER.warn("mto-stock call '{}' not made: {}", operation, throwable.toString());
            return new StockNotCalledException("mto-stock was not called for '" + operation + "': " + throwable.getMessage(), throwable);
        }
        LOGGER.warn("mto-stock call '{}' failed: {}", operation, throwable.toString());
        return new StockUnavailableException("mto-stock is unavailable for '" + operation + "': " + throwable.getMessage(), throwable);
    }

    /**
     * Si el fallo dice que la peticion seguro no salio de este proceso: no hubo token (cualquier fallo al pedirlo
     * a Keycloak), o no hubo conexion con mto-stock (rechazada, sin abrirse en su plazo, o un host que no se
     * resuelve). Un plazo de lectura, una conexion cortada o un 5xx no lo dicen: la peticion pudo llegar.
     * Para el circuito siguen siendo una caida: esto solo decide si la linea queda en duda.
     */
    static boolean neverLeft(Throwable throwable) {
        Set<Throwable> seen = new java.util.HashSet<>();
        for (Throwable cause = throwable; cause != null && seen.add(cause); cause = cause.getCause()) {
            if (cause instanceof OAuth2AuthorizationException || cause instanceof ConnectException
                    || cause instanceof HttpConnectTimeoutException || cause instanceof UnknownHostException
                    || cause instanceof UnresolvedAddressException) {
                return true;
            }
        }
        return false;
    }

    /** El cuerpo de error de mto-stock, o null si no se puede leer (un proxy, un cuerpo vacio...). */
    private static ErrorPayload errorOf(RestClientResponseException response) {
        try {
            return response.getResponseBodyAs(ErrorPayload.class);
        } catch (RuntimeException unreadable) {
            return null;
        }
    }

    record MaterialPayload(UUID id, String code, String name, String unitOfMeasure, Boolean active) {
        StockMaterial toMaterial() {
            return new StockMaterial(id, code, name, unitOfMeasure, active);
        }
    }

    record ProjectPayload(UUID id, String code, String name, Boolean active) {
    }

    /** Lo que se lee del JSON de error de mto-stock: su codigo estable y su mensaje. */
    record ErrorPayload(String errorCode, String message) {
    }

    record PagePayload<T>(List<T> content) {
    }
}
