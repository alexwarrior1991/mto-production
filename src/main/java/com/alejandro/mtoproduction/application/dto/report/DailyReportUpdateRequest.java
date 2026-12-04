package com.alejandro.mtoproduction.application.dto.report;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkShift;

import java.time.LocalDate;

/**
 * Modificacion de un parte en borrador. Su equipo y su paquete no cambian: un parte de otro equipo es otro
 * parte.
 *
 * <p>Ejemplo, {@code PATCH /daily-reports/{id}} con {@code application/merge-patch+json}:</p>
 * <pre>{@code
 * {"incidents": "Lluvia desde las 03:00", "notes": null, "version": 1}
 * }</pre>
 */
public record DailyReportUpdateRequest(
        LocalDate reportDate,
        WorkShift shift,
        String notes,
        String incidents,
        Long version
) {
}
