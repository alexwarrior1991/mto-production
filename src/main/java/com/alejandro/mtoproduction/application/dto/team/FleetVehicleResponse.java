package com.alejandro.mtoproduction.application.dto.team;

import java.util.UUID;

/**
 * Un vehiculo de la flota, tal como llego de {@code mto-resources}, con su mismo id: lo justo para elegirlo
 * en un parte. {@code mobility} y {@code operationalStatus} son los valores de {@code mto-resources}, como texto.
 */
public record FleetVehicleResponse(
        UUID id,
        String code,
        String name,
        String typeCode,
        String typeName,
        String mobility,
        boolean active,
        Boolean available,
        String operationalStatus
) {
}
