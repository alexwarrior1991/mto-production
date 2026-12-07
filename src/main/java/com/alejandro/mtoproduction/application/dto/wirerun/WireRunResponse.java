package com.alejandro.mtoproduction.application.dto.wirerun;

import com.alejandro.mtoproduction.application.dto.common.AuditMetadataResponse;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireSystem;

import java.math.BigDecimal;
import java.util.UUID;

/** Un canton. {@code executionPackageId} es el paquete de su via, que dicen sus perfiles; nulo si aun no ha llegado ninguno. */
public record WireRunResponse(
        UUID id,
        String code,
        Long trackId,
        Long executionPackageId,
        BigDecimal startKp,
        BigDecimal endKp,
        BigDecimal lengthM,
        String notes,
        Boolean enabled,
        Long version,
        AuditMetadataResponse audit,
        /** Lo que se tiende en el: de ello depende que actividades le aplican. */
        WireSystem system
) {
}
