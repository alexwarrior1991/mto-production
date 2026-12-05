package com.alejandro.mtoproduction.infrastructure.persistence.entity;

import java.util.UUID;

/**
 * Una persona de un equipo tal como la cuenta {@code mto-resources} en el evento del equipo: su jefe, su
 * supervisor, su jefe de supervisores o uno de sus linemen. Se guarda como JSON en {@code production_team}.
 */
public record TeamPerson(UUID personId, String code, String fullName, String username, String category) {
}
