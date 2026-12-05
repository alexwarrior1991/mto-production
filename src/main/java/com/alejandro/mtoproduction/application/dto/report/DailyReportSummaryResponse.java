package com.alejandro.mtoproduction.application.dto.report;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportStatus;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkShift;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.UUID;

/** Un parte en una lista: sin sus lineas, con cuantas tiene, cuanta gente trabajo y cuantas horas. */
public record DailyReportSummaryResponse(
        UUID id,
        String code,
        LocalDate reportDate,
        WorkShift shift,
        DailyReportStatus status,
        UUID teamId,
        String teamCode,
        String teamName,
        Long executionPackageId,
        long entries,
        long people,
        BigDecimal personHours,
        Long version
) {
}
