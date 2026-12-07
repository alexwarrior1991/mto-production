package com.alejandro.mtoproduction.application.dto.element;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElementType;

import java.math.BigDecimal;
import java.util.UUID;

/**
 * Algo que hay que construir, tal como llego de {@code mto-configuration}. {@code sourceEntityId} es su id
 * alli; {@code parentSourceId}, el del perfil de una mensula o del poste de un seccionador.
 */
public record WorkElementResponse(
        UUID id,
        WorkElementType type,
        Long sourceEntityId,
        String code,
        Long trackId,
        Long executionPackageId,
        Long stationId,
        BigDecimal kp,
        Integer orderInTrack,
        Long parentSourceId,
        boolean hasFoundation,
        boolean hasAnchorage,
        boolean hasPortal,
        String foundationCode,
        String poleTypeCode,
        String portalCode,
        String anchorageCodes,
        String sectioningCodes,
        String profileStatus,
        boolean enabled,
        /** Si es un soporte de catenaria rigida (o la mensula de uno): no lleva poste que izar. */
        boolean rigid
) {
}
