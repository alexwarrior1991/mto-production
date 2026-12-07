package com.alejandro.mtoproduction.application.dto.wirerun;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireSystem;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Modificacion de un canton. Su via no cambia: un canton de otra via es otro canton.
 *
 * <p>Ejemplo, {@code PATCH /wire-runs/{id}} con {@code application/merge-patch+json}:</p>
 * <pre>{@code
 * {"lengthM": 1231.500, "notes": null, "version": 0}
 * }</pre>
 */
public record WireRunUpdateRequest(
        @Size(max = 40) String code,
        @Digits(integer = 9, fraction = 3) BigDecimal startKp,
        @Digits(integer = 9, fraction = 3) BigDecimal endKp,
        @DecimalMin(value = "0", inclusive = false) @Digits(integer = 9, fraction = 3) BigDecimal lengthM,
        @Size(max = 500) String notes,
        Boolean enabled,
        Long version,
        /** Solo cambia mientras no haya nada registrado sobre el: lo registrado se mide con su sistema. */
        WireSystem system
) {

    public WireRunUpdateRequest(String code, BigDecimal startKp, BigDecimal endKp, BigDecimal lengthM, String notes, Boolean enabled,
                                Long version) {
        this(code, startKp, endKp, lengthM, notes, enabled, version, null);
    }
}
