package com.alejandro.mtoproduction.application.dto.team;

import java.util.UUID;

/** Una persona de un equipo, tal como la cuenta {@code mto-resources}. */
public record TeamPersonResponse(UUID personId, String code, String fullName, String username, String category) {
}
