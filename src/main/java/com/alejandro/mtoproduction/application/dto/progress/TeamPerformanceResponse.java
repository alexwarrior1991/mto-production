package com.alejandro.mtoproduction.application.dto.progress;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Lo que rindio un equipo en una actividad entre dos fechas: cuanto hizo, en cuantos dias y con cuantas
 * horas de persona. Las horas de un parte se reparten a partes iguales entre sus lineas.
 */
public record TeamPerformanceResponse(
        UUID teamId,
        String teamCode,
        String teamName,
        String activityCode,
        String activityName,
        WorkUnit unit,
        BigDecimal quantity,
        long days,
        BigDecimal perDay,
        BigDecimal personHours,
        BigDecimal perPersonHour
) {
}
