package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.exception.IdempotencyKeyConflictException;
import com.alejandro.mtoproduction.application.exception.ValidationException;
import com.alejandro.mtoproduction.configuration.security.CurrentUserService;
import jakarta.persistence.EntityManager;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

import java.lang.reflect.RecordComponent;
import java.math.BigDecimal;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Instant;
import java.util.Arrays;
import java.util.HexFormat;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

/**
 * Las escrituras idempotentes de un parte (la cabecera {@code Idempotency-Key}): la pieza de
 * {@code mto-stock}, mas simple. Quien escribe desde la obra puede quedarse sin respuesta, y sin esto un
 * reintento duplicaria los metros de un canton o una linea de material.
 *
 * <p>{@link #claim} se llama <strong>lo primero, dentro de la transaccion de la escritura</strong>: un
 * {@code insert ... on conflict do nothing} cuyo recuento de filas es la respuesta, nunca leer y luego
 * escribir. Una fila: la escritura corre y {@link #complete} apunta lo que creo, en la misma transaccion.
 * Ninguna: ya se hizo. Con el mismo cuerpo se devuelve lo que se creo, <strong>tal como esta ahora y sin
 * volver a comprobar ninguna regla</strong> (la primera pudo gastar lo que quedaba del canton); con otro
 * cuerpo, 409 {@code IDEM-001}. Una escritura que falla se lleva su reclamacion al revertir, asi que el
 * reintento de algo rechazado corre como una peticion nueva.</p>
 *
 * <p>La clave es de quien la manda (el usuario del token) y de la operacion. Sin clave, nada cambia.</p>
 */
@Component
@RequiredArgsConstructor
class IdempotentRequests {

    static final String CREATE_REPORT = "CREATE_REPORT";
    static final String ADD_ENTRIES = "ADD_ENTRIES";
    static final String ADD_MATERIAL = "ADD_MATERIAL";

    /** De 1 a 255 caracteres ASCII visibles, como en mto-stock. */
    private static final Pattern KEY = Pattern.compile("[\\x21-\\x7E]{1,255}");

    private final EntityManager entityManager;
    private final CurrentUserService currentUser;

    /**
     * Reclama la clave para esta escritura. Vacio: es la primera vez (o no hay clave) y la escritura corre.
     * Con valor: ya se hizo, y son los ids de lo que creo.
     *
     * @param request lo que se pide: el cuerpo y, si escribe dentro de un parte, su id
     */
    @Transactional(propagation = Propagation.MANDATORY)
    Optional<List<UUID>> claim(String operation, String key, Object... request) {
        if (key == null) {
            return Optional.empty();
        }
        if (!KEY.matcher(key).matches()) {
            throw new ValidationException("Idempotency-Key: from 1 to 255 visible ASCII characters");
        }
        String hash = fingerprint(request);
        int claimed = entityManager.createNativeQuery("""
                        insert into idempotent_request (operation, created_by, idempotency_key, request_hash)
                        values (:operation, :caller, :key, :hash)
                        on conflict (operation, created_by, idempotency_key) do nothing
                        """)
                .setParameter("operation", operation)
                .setParameter("caller", caller())
                .setParameter("key", key)
                .setParameter("hash", hash)
                .executeUpdate();
        if (claimed == 1) {
            return Optional.empty();
        }
        Object[] stored = (Object[]) entityManager.createNativeQuery("""
                        select request_hash, resource_ids from idempotent_request
                         where operation = :operation and created_by = :caller and idempotency_key = :key
                        """)
                .setParameter("operation", operation)
                .setParameter("caller", caller())
                .setParameter("key", key)
                .getSingleResult();
        if (!hash.equals(stored[0])) {
            throw new IdempotencyKeyConflictException("Idempotency-Key %s was already used with a different request".formatted(key));
        }
        String ids = (String) stored[1];
        return Optional.of(ids == null || ids.isBlank() ? List.of() : Arrays.stream(ids.split(",")).map(UUID::fromString).toList());
    }

    /** Apunta lo que creo la escritura que reclamo la clave, en su misma transaccion. Sin clave no hace nada. */
    @Transactional(propagation = Propagation.MANDATORY)
    void complete(String operation, String key, List<UUID> created) {
        if (key == null) {
            return;
        }
        entityManager.createNativeQuery("""
                        update idempotent_request set resource_ids = :ids
                         where operation = :operation and created_by = :caller and idempotency_key = :key
                        """)
                .setParameter("ids", String.join(",", created.stream().map(UUID::toString).toList()))
                .setParameter("operation", operation)
                .setParameter("caller", caller())
                .setParameter("key", key)
                .executeUpdate();
    }

    /** Olvida las claves usadas por primera vez antes de {@code cutoff}. Un reintento posterior es una peticion nueva. */
    @Transactional
    int purgeBefore(Instant cutoff) {
        return entityManager.createNativeQuery("delete from idempotent_request where created_at < :cutoff")
                .setParameter("cutoff", cutoff)
                .executeUpdate();
    }

    private String caller() {
        return currentUser.getUsername().orElse("system");
    }

    /**
     * SHA-256 de lo que se pide: de cada record, sus componentes con valor, por nombre; los decimales por
     * su valor (1.0 y 1.00 son la misma peticion). Un campo opcional que se anada despues y no venga no
     * cambia la huella de las peticiones que ya existen.
     */
    static String fingerprint(Object... parts) {
        StringBuilder text = new StringBuilder();
        for (Object part : parts) {
            append(text, part);
            text.append('\n');
        }
        try {
            return HexFormat.of().formatHex(MessageDigest.getInstance("SHA-256").digest(text.toString().getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException(exception);
        }
    }

    private static void append(StringBuilder text, Object value) {
        switch (value) {
            case null -> text.append("null");
            case BigDecimal decimal -> text.append(decimal.stripTrailingZeros().toPlainString());
            case Iterable<?> items -> {
                text.append('[');
                items.forEach(item -> {
                    append(text, item);
                    text.append(',');
                });
                text.append(']');
            }
            case Record record -> {
                text.append('{');
                for (RecordComponent component : record.getClass().getRecordComponents()) {
                    Object componentValue;
                    try {
                        componentValue = component.getAccessor().invoke(record);
                    } catch (ReflectiveOperationException exception) {
                        throw new IllegalStateException(exception);
                    }
                    if (componentValue != null) {
                        text.append(component.getName()).append('=');
                        append(text, componentValue);
                        text.append(';');
                    }
                }
                text.append('}');
            }
            default -> text.append(value);
        }
    }
}
