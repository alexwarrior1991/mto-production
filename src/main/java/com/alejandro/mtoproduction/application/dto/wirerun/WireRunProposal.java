package com.alejandro.mtoproduction.application.dto.wirerun;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireSystem;

import java.math.BigDecimal;

/**
 * Un canton propuesto para una via: el tramo entre dos perfiles con anclaje consecutivos. No esta guardado:
 * se revisa y se da de alta. {@code exists} dice que ya hay un canton con esos mismos kp.
 */
public record WireRunProposal(
        String code,
        Long trackId,
        BigDecimal startKp,
        BigDecimal endKp,
        BigDecimal lengthM,
        String startProfile,
        String endProfile,
        boolean exists,
        /** Lo que el diseno no admite tal cual (un canton mas largo que el maximo); nulo si nada. Se propone igual. */
        String warning,
        /** El sistema del tramo: el de rigida lo dicen sus soportes; el de los demas, quien pide la propuesta. */
        WireSystem system
) {
}
