package com.alejandro.mtoproduction.application.dto.report;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

/** Por que se rechaza un parte: es lo que lee quien tiene que corregirlo. */
public record RejectRequest(@NotBlank @Size(max = 500) String reason) {
}
