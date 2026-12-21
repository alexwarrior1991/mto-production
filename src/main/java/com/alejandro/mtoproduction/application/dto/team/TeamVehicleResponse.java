package com.alejandro.mtoproduction.application.dto.team;

import java.util.UUID;

/** Un vehiculo de un equipo, tal como lo cuenta {@code mto-resources}; {@code main} es el principal. */
public record TeamVehicleResponse(UUID id, String code, boolean main) {
}
