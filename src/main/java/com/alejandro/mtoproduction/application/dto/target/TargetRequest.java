package com.alejandro.mtoproduction.application.dto.target;

import jakarta.validation.constraints.NotNull;

import java.time.LocalDate;

/**
 * Lo previsto de una actividad en un paquete: {@code PUT /targets/{executionPackageId}/{activityCode}} lo
 * crea o lo sustituye. {@code version} es la leida al modificar uno que existe; sin ella al crearlo.
 */
public record TargetRequest(@NotNull LocalDate plannedStart, @NotNull LocalDate plannedEnd, Long version) {
}
