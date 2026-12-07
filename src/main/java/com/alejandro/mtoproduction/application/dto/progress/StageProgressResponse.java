package com.alejandro.mtoproduction.application.dto.progress;

import com.alejandro.mtoproduction.domain.model.PlannedProgress;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkStage;

import java.math.BigDecimal;

/**
 * Como va una fase de la obra (la cimentacion, los postes, las mensulas, el tendido, los equipos): sus
 * actividades con algo que hacer, ponderadas por su peso como el total. {@code plannedRatio} y {@code status}
 * salen de las que tienen previsto, y son nulos si ninguna lo tiene. {@code activities} cuenta las que entran.
 */
public record StageProgressResponse(
        WorkStage stage,
        BigDecimal ratio,
        BigDecimal plannedRatio,
        PlannedProgress.Status status,
        int activities
) {
}
