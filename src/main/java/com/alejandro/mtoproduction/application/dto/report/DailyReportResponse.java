package com.alejandro.mtoproduction.application.dto.report;

import com.alejandro.mtoproduction.application.dto.common.AuditMetadataResponse;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportStatus;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkShift;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.util.List;
import java.util.UUID;

/** Un parte entero: quien trabajo y que se hizo. */
public record DailyReportResponse(
        UUID id,
        String code,
        LocalDate reportDate,
        WorkShift shift,
        DailyReportStatus status,
        UUID teamId,
        String teamCode,
        String teamName,
        Long executionPackageId,
        String notes,
        String incidents,
        List<ReportPersonResponse> people,
        BigDecimal personHours,
        List<ProgressEntryResponse> entries,
        Instant submittedAt,
        String submittedBy,
        Instant approvedAt,
        String approvedBy,
        Instant rejectedAt,
        String rejectedBy,
        String rejectionReason,
        Long version,
        AuditMetadataResponse audit
) {
}
