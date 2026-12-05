package com.alejandro.mtoproduction.application.dto.report;

import jakarta.validation.constraints.DecimalMax;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotNull;

import java.math.BigDecimal;
import java.util.UUID;

/** Una persona que trabajo en el parte y sus horas. */
public record ReportPersonRequest(
        @NotNull UUID personId,
        @NotNull @DecimalMin("0") @DecimalMax("24") @Digits(integer = 2, fraction = 2) BigDecimal hours
) {
}
