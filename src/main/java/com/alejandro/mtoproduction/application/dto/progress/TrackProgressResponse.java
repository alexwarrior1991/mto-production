package com.alejandro.mtoproduction.application.dto.progress;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireSystem;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElementType;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkScope;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * La tira de una via: sus elementos en el orden fisico con el estado de cada actividad, y sus cantones con
 * los metros de cada una. Es lo que dibujan las dos aplicaciones, sin calcular nada.
 */
public record TrackProgressResponse(
        Long trackId,
        Long executionPackageId,
        BigDecimal ratio,
        List<Activity> activities,
        List<Element> elements,
        List<WireRun> wireRuns
) {

    /** Una actividad con algo que hacer en la via: la columna de la tira. */
    public record Activity(String code, String name, WorkScope scope, WorkUnit unit, BigDecimal total, BigDecimal done, BigDecimal ratio) {
    }

    /** Como esta una actividad sobre un elemento. */
    public enum CellState {
        /** En un parte enviado o aprobado, o puesta a mano: cuenta. */
        DONE,
        /** En un parte en borrador: registrada, todavia no cuenta. */
        DRAFT,
        PENDING
    }

    /**
     * Lo que hay registrado en una celda; {@code PENDING} sin parte. Una puesta a mano es {@code DONE} sin parte y
     * con su {@code markingId}: es la que se puede desmarcar.
     */
    public record Cell(CellState state, UUID reportId, String reportCode, LocalDate reportDate, UUID markingId) {
    }

    /**
     * Un elemento con sus celdas por codigo de actividad. Una actividad que no le aplica no esta en el mapa.
     * Un elemento retirado en el origen solo sale si tiene algo registrado.
     */
    public record Element(UUID id, WorkElementType type, String code, BigDecimal kp, Integer orderInTrack, Long parentSourceId,
                          Long sourceEntityId, boolean enabled, Map<String, Cell> cells) {
    }

    /** Un canton con los metros de cada actividad: los que cuentan y los que estan en un borrador. */
    public record WireRun(UUID id, String code, BigDecimal startKp, BigDecimal endKp, BigDecimal lengthM, boolean enabled,
                          Map<String, Metres> metres, WireSystem system) {
    }

    /** {@code manual}: de lo que cuenta ({@code done}), cuanto se puso a mano. */
    public record Metres(BigDecimal done, BigDecimal draft, BigDecimal manual) {
    }
}
