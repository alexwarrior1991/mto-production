package com.alejandro.mtoproduction.application.dto.target;

import com.alejandro.mtoproduction.application.dto.common.AuditMetadataResponse;

import java.time.LocalDate;
import java.util.UUID;

public record TargetResponse(
        UUID id,
        Long executionPackageId,
        String activityCode,
        String activityName,
        LocalDate plannedStart,
        LocalDate plannedEnd,
        Long version,
        AuditMetadataResponse audit
) {
}
