package com.alejandro.mtoproduction.application.service.impl;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * Como se lee lo que trae un evento de otro servicio. Su {@code values} es un mapa sin tipos, y el contrato
 * solo promete anadir claves: lo que no esta o no tiene la forma esperada se lee como ausente, nunca falla.
 */
final class EventValues {

    private EventValues() {
    }

    static Optional<BigDecimal> number(Object value) {
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(new BigDecimal(value.toString()));
        } catch (NumberFormatException invalid) {
            return Optional.empty();
        }
    }

    static Optional<Long> id(Object value) {
        return number(value).map(BigDecimal::longValue);
    }

    static Optional<UUID> uuid(Object value) {
        if (value == null) {
            return Optional.empty();
        }
        try {
            return Optional.of(UUID.fromString(value.toString()));
        } catch (IllegalArgumentException invalid) {
            return Optional.empty();
        }
    }

    static Optional<String> text(Object value) {
        if (value == null || value.toString().isBlank()) {
            return Optional.empty();
        }
        return Optional.of(value.toString().trim());
    }

    /** Un booleano del evento: {@code true}/{@code false} o su texto; cualquier otra cosa no se sabe. */
    static Optional<Boolean> bool(Object value) {
        if (value instanceof Boolean flag) {
            return Optional.of(flag);
        }
        return text(value).filter(flag -> flag.equalsIgnoreCase("true") || flag.equalsIgnoreCase("false")).map(Boolean::valueOf);
    }

    /** Un objeto anidado ({@code track}, {@code profile}...); vacio si no viene o no es un objeto. */
    static Map<?, ?> object(Object value) {
        return value instanceof Map<?, ?> map ? map : Map.of();
    }

    static List<?> list(Object value) {
        return value instanceof List<?> list ? list : List.of();
    }

    /** El {@code code} de una referencia a catalogo, {@code {id, code}}. */
    static Optional<String> code(Object reference) {
        return text(object(reference).get("code"));
    }

    /** Los {@code code} de una lista de referencias a catalogo, separados por comas; nulo si no hay ninguno. */
    static String codes(Object references) {
        String joined = list(references).stream()
                .map(EventValues::code)
                .flatMap(Optional::stream)
                .collect(Collectors.joining(","));
        return joined.isEmpty() ? null : truncate(joined, 500);
    }

    static String truncate(String value, int length) {
        return value == null || value.length() <= length ? value : value.substring(0, length);
    }
}
