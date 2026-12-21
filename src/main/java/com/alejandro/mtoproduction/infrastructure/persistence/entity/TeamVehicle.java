package com.alejandro.mtoproduction.infrastructure.persistence.entity;

import java.util.UUID;

/**
 * Un vehiculo de un equipo tal como lo cuenta {@code mto-resources} en el evento del equipo; {@code main} es
 * el principal, el mismo que su {@code defaultVehicle}. Se guarda como JSON en {@code production_team}.
 */
public record TeamVehicle(UUID id, String code, boolean main) {
}
