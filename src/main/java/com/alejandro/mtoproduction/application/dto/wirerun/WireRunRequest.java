package com.alejandro.mtoproduction.application.dto.wirerun;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireSystem;
import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;

/**
 * Alta de un canton. Sin {@code lengthM} vale la distancia entre sus dos kp.
 *
 * <p>Ejemplo, {@code POST /wire-runs}:</p>
 * <pre>{@code
 * {"code": "C-03", "trackId": 52, "startKp": 68205.000, "endKp": 69430.000, "lengthM": 1225.000}
 * }</pre>
 */
public record WireRunRequest(
        @NotBlank @Size(max = 40) String code,
        @NotNull Long trackId,
        @NotNull @Digits(integer = 9, fraction = 3) BigDecimal startKp,
        @NotNull @Digits(integer = 9, fraction = 3) BigDecimal endKp,
        @DecimalMin(value = "0", inclusive = false) @Digits(integer = 9, fraction = 3) BigDecimal lengthM,
        @Size(max = 500) String notes,
        /** Lo que se tiende en el; sin el, catenaria flexible. */
        WireSystem system
) {

    /** Un canton de catenaria flexible, que es lo que eran todos. */
    public WireRunRequest(String code, Long trackId, BigDecimal startKp, BigDecimal endKp, BigDecimal lengthM, String notes) {
        this(code, trackId, startKp, endKp, lengthM, notes, null);
    }
}
