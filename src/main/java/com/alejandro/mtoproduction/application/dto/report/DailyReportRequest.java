package com.alejandro.mtoproduction.application.dto.report;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkShift;
import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;
import java.util.UUID;

/**
 * Alta de un parte diario: de un equipo, una fecha y un turno, en uno de los paquetes del equipo. Nace en
 * borrador con la dotacion del equipo (su jefe y sus linemen) a 8 horas cada uno, que luego se ajusta.
 *
 * <p>Ejemplo, {@code POST /daily-reports}:</p>
 * <pre>{@code
 * {"reportDate": "2026-12-04", "shift": "NIGHT", "teamId": "d0000000-…", "executionPackageId": 5}
 * }</pre>
 */
public record DailyReportRequest(
        @NotNull LocalDate reportDate,
        @NotNull WorkShift shift,
        @NotNull UUID teamId,
        @NotNull Long executionPackageId,
        String notes,
        String incidents
) {
}
