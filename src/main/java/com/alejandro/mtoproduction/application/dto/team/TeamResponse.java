package com.alejandro.mtoproduction.application.dto.team;

import java.util.List;
import java.util.UUID;

/**
 * Un equipo de construccion, tal como llego de {@code mto-resources}, con su mismo id. {@code crew} es quien
 * trabaja: el jefe y sus linemen, que es de lo que parte un parte diario, como de sus {@code vehicles}.
 */
public record TeamResponse(
        UUID id,
        String code,
        String name,
        boolean active,
        List<Long> executionPackageIds,
        TeamPersonResponse leader,
        TeamPersonResponse supervisor,
        TeamPersonResponse chiefSupervisor,
        List<TeamPersonResponse> members,
        List<TeamPersonResponse> crew,
        String defaultVehicleCode,
        List<TeamVehicleResponse> vehicles
) {
}
