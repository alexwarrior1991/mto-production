package com.alejandro.mtoproduction.application.dto.report;

import com.fasterxml.jackson.annotation.JsonCreator;

import jakarta.validation.constraints.DecimalMin;
import jakarta.validation.constraints.Digits;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Lo que se hizo de una actividad: sobre varios elementos de una vez (una actividad que se mide en unidades:
 * doce macizos hormigonados son una peticion con sus doce {@code elementIds}), o unos metros sobre un canton
 * (una que se mide en metros: {@code wireRunId} y {@code quantity}).
 *
 * <p>Ejemplos, {@code POST /daily-reports/{id}/entries}:</p>
 * <pre>{@code
 * {"activityCode": "FOUNDATION_CONCRETE", "elementIds": ["…", "…"]}
 * {"activityCode": "MESSENGER_STRINGING", "wireRunId": "…", "quantity": 640.5, "notes": "Hasta el poste 68-2.05"}
 * {"activityCode": "MESSENGER_STRINGING", "wireRunId": "…", "fromKp": 68000, "toKp": 68640.5}
 * }</pre>
 */
public record ProgressEntriesRequest(
        @NotBlank String activityCode,
        @Size(max = 500) List<UUID> elementIds,
        UUID wireRunId,
        @DecimalMin(value = "0", inclusive = false) @Digits(integer = 9, fraction = 3) BigDecimal quantity,
        @Size(max = 500) String notes,
        /** Entre que KP se tendio, sobre un canton: los dos o ninguno. Con ellos y sin {@code quantity}, los metros son su distancia. */
        @Digits(integer = 9, fraction = 3) BigDecimal fromKp,
        @Digits(integer = 9, fraction = 3) BigDecimal toKp
) {

    @JsonCreator
    public ProgressEntriesRequest {
    }

    /** Sin decir entre que KP. */
    public ProgressEntriesRequest(String activityCode, List<UUID> elementIds, UUID wireRunId, BigDecimal quantity, String notes) {
        this(activityCode, elementIds, wireRunId, quantity, notes, null, null);
    }
}
