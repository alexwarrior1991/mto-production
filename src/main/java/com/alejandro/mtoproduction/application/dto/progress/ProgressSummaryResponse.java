package com.alejandro.mtoproduction.application.dto.progress;

import com.alejandro.mtoproduction.domain.model.PlannedProgress;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

/**
 * El avance de un paquete, o de toda la obra sin {@code executionPackageId}. El total pondera cada
 * actividad por su peso; una actividad sin nada que hacer no cuenta. {@code stages} da lo mismo fase a fase.
 */
public record ProgressSummaryResponse(
        Long executionPackageId,
        LocalDate asOf,
        BigDecimal ratio,
        BigDecimal plannedRatio,
        PlannedProgress.Status status,
        List<ActivityProgressResponse> activities,
        /** El avance de cada fase con algo que hacer, en el orden de la obra. */
        List<StageProgressResponse> stages
) {
}
