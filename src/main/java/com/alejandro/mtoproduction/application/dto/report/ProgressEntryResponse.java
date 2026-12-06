package com.alejandro.mtoproduction.application.dto.report;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElementType;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Una linea de avance. Trae {@code element} o {@code wireRun}, uno de los dos. {@code warning} solo viene al
 * registrarla, y es un aviso, no un rechazo: la linea esta guardada.
 */
public record ProgressEntryResponse(
        UUID id,
        String activityCode,
        String activityName,
        WorkUnit unit,
        ElementRef element,
        WireRunRef wireRun,
        BigDecimal quantity,
        String notes,
        String warning,
        /** Entre que KP se tendio, si se dijo; solo sobre un canton. */
        BigDecimal fromKp,
        BigDecimal toKp
) {

    public record ElementRef(UUID id, WorkElementType type, String code, Long trackId, BigDecimal kp, boolean enabled) {
    }

    public record WireRunRef(UUID id, String code, Long trackId, BigDecimal lengthM) {
    }
}
