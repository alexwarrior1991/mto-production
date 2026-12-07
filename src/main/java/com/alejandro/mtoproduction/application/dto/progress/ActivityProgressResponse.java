package com.alejandro.mtoproduction.application.dto.progress;

import com.alejandro.mtoproduction.domain.model.PlannedProgress;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkScope;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkStage;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;

import java.math.BigDecimal;
import java.time.LocalDate;

/**
 * Como va una actividad: cuanto hay que hacer, cuanto esta hecho y, si tiene previsto, cuanto deberia llevar
 * hoy. {@code ratio} y {@code plannedRatio} son fracciones de 0 a 1; nulos si no hay nada que hacer o no hay
 * previsto.
 */
public record ActivityProgressResponse(
        String activityCode,
        String activityName,
        Integer sortOrder,
        WorkScope scope,
        WorkUnit unit,
        BigDecimal weight,
        BigDecimal total,
        BigDecimal done,
        BigDecimal pending,
        BigDecimal ratio,
        LocalDate plannedStart,
        LocalDate plannedEnd,
        BigDecimal plannedRatio,
        PlannedProgress.Status status,
        /** La fase de la obra a la que pertenece: con ella se agrupa el panel. */
        WorkStage stage
) {
}
