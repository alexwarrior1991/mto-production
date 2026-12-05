package com.alejandro.mtoproduction.application.dto.activity;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Lo unico que cambia de una actividad: su nombre, su orden, su peso en el avance total y si esta activa. Su
 * codigo, sobre que se mide y a que aplica no cambian.
 *
 * <p>Ejemplo, {@code PATCH /activities/FOUNDATION_CONCRETE} con {@code application/merge-patch+json}:</p>
 * <pre>{@code
 * {"weight": 5, "version": 0}
 * }</pre>
 */
public record ActivityUpdateRequest(
        @Size(max = 150) String name,
        Integer sortOrder,
        @DecimalMin("0") @Digits(integer = 4, fraction = 2) BigDecimal weight,
        Boolean active,
        Long version
) {
}
