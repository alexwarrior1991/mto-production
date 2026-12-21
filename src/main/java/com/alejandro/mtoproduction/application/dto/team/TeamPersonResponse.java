package com.alejandro.mtoproduction.application.dto.team;

import java.util.UUID;

/** Una persona de un equipo, tal como la cuenta {@code mto-resources}; {@code userId} es su usuario de Keycloak, si lo tiene. */
public record TeamPersonResponse(UUID personId, String code, String fullName, String username, String category, String userId) {
}
