package com.alejandro.mtoproduction.application.dto.marking;

import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Lo que se marca (o se desmarca) a mano, sin parte diario: unas actividades sobre todo lo que les falta en unas
 * vias de un paquete, o solo sobre los elementos y los cantones que se digan.
 *
 * <p>Un poste en {@code elementIds} vale tambien para lo que cuelga de el: sus mensulas en una actividad de
 * mensula, sus seccionadores en una de seccionador. Con alguna seleccion, cada actividad necesita la suya: una de
 * tendido, sus {@code wireRunIds} o su tramo ({@code fromKp}, {@code toKp}); las demas, {@code elementIds}.</p>
 *
 * <p>Ejemplos, {@code POST /progress/markings}:</p>
 * <pre>{@code
 * {"executionPackageId": 4, "trackIds": [7, 8], "activityCodes": ["FOUNDATION_CONCRETE", "POLE_ERECTION"]}
 * {"executionPackageId": 4, "trackIds": [7], "activityCodes": ["POLE_ERECTION"], "elementIds": ["…", "…"]}
 * {"executionPackageId": 4, "trackIds": [7], "activityCodes": ["MESSENGER_STRINGING"], "wireRunIds": ["…"], "fromKp": 68000, "toKp": 68640.5}
 * }</pre>
 *
 * @param trackIds   solo en esas vias; sin ninguna, en todo el paquete
 * @param elementIds solo sobre esos elementos
 * @param wireRunIds solo sobre esos cantones
 * @param fromKp     con {@code toKp}, solo lo que cae de cada canton entre los dos
 */
public record MarkingRequest(
        @NotNull Long executionPackageId,
        @Size(max = 500) List<@NotNull Long> trackIds,
        @NotEmpty @Size(max = 100) List<@NotBlank String> activityCodes,
        @Size(max = 2000) List<@NotNull UUID> elementIds,
        @Size(max = 500) List<@NotNull UUID> wireRunIds,
        @Digits(integer = 9, fraction = 3) BigDecimal fromKp,
        @Digits(integer = 9, fraction = 3) BigDecimal toKp,
        @Size(max = 500) String notes
) {

    public MarkingRequest {
        trackIds = trackIds == null ? List.of() : List.copyOf(new java.util.LinkedHashSet<>(trackIds));
        elementIds = elementIds == null ? List.of() : List.copyOf(new java.util.LinkedHashSet<>(elementIds));
        wireRunIds = wireRunIds == null ? List.of() : List.copyOf(new java.util.LinkedHashSet<>(wireRunIds));
    }
}
