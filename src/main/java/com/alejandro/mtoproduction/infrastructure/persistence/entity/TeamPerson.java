package com.alejandro.mtoproduction.infrastructure.persistence.entity;

import java.util.UUID;

/**
 * Una persona de un equipo tal como la cuenta {@code mto-resources} en el evento del equipo: su jefe, su
 * supervisor, su jefe de supervisores o uno de sus linemen. Se guarda como JSON en {@code production_team}.
 * {@code userId} es su usuario de Keycloak; nulo si no tiene, o en lo guardado antes de que el evento lo trajera.
 */
public record TeamPerson(UUID personId, String code, String fullName, String username, String category, String userId) {
}
