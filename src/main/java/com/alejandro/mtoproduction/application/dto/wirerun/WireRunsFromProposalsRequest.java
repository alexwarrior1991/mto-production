package com.alejandro.mtoproduction.application.dto.wirerun;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireSystem;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.List;

/**
 * Dar de alta de una vez los cantones propuestos de unas vias que todavia no tienen ninguno.
 *
 * @param system el sistema de lo que va con poste, como en la propuesta: flexible si no se dice, o tranviaria
 */
public record WireRunsFromProposalsRequest(@NotEmpty @Size(max = 500) List<@NotNull Long> trackIds, WireSystem system) {
}
