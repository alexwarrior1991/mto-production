package com.alejandro.mtoproduction.infrastructure.web.exception;

import com.alejandro.mtoproduction.application.exception.BusinessException;
import com.alejandro.mtoproduction.application.exception.DuplicateCodeException;
import com.alejandro.mtoproduction.application.exception.IdempotencyKeyConflictException;
import com.alejandro.mtoproduction.application.exception.NotFoundException;
import com.alejandro.mtoproduction.application.exception.ProgressRuleException;
import com.alejandro.mtoproduction.application.exception.ReportRuleException;
import com.alejandro.mtoproduction.application.exception.ScopeDeniedException;
import com.alejandro.mtoproduction.application.exception.StaleVersionException;
import com.alejandro.mtoproduction.application.exception.ValidationException;

import java.util.Map;

/**
 * Codigo de error estable por tipo de excepcion, para que un cliente distinga la causa sin
 * analizar el mensaje. El prefijo sale del agregado en los 404 y 409 de codigo duplicado.
 */
final class BusinessErrorCodeResolver {

    private static final Map<String, String> AGGREGATE_PREFIXES = Map.ofEntries(
            Map.entry("Daily report", "RPT"),
            Map.entry("Progress entry", "PRG"),
            Map.entry("Wire run", "WRN"),
            Map.entry("Activity", "WAC"),
            Map.entry("Activity target", "TGT"),
            Map.entry("Work element", "ELM"),
            Map.entry("Team", "PTM"),
            Map.entry("Material usage", "PMU"),
            Map.entry("Progress marking", "PMK")
    );

    private BusinessErrorCodeResolver() {
    }

    static String resolve(BusinessException exception) {
        return switch (exception) {
            case NotFoundException notFound -> aggregateCode(notFound.getAggregate(), "404", "APP-404");
            case DuplicateCodeException duplicate -> aggregateCode(duplicate.getAggregate(), "409", "APP-409");
            case ReportRuleException ignored -> "RPT-001";
            case ProgressRuleException ignored -> "PRG-001";
            case ScopeDeniedException ignored -> "SCP-403";
            case StaleVersionException ignored -> "CON-001";
            case IdempotencyKeyConflictException ignored -> "IDEM-001";
            case ValidationException ignored -> "VAL-001";
            default -> "BUS-001";
        };
    }

    private static String aggregateCode(String aggregate, String suffix, String fallback) {
        String prefix = aggregate == null ? null : AGGREGATE_PREFIXES.get(aggregate);
        return prefix == null ? fallback : "%s-%s".formatted(prefix, suffix);
    }
}
