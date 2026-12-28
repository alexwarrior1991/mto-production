package com.alejandro.mtoproduction.application.dto.marking;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/**
 * Lo que hizo marcar o desmarcar, actividad a actividad.
 *
 * @param markingId la marca, con la que se deshace; nulo si no habia nada que marcar, y al desmarcar
 */
public record MarkingResultResponse(UUID markingId, List<Line> lines) {

    /**
     * @param changed     cuanto se marco (o se desmarco) ahora, en la unidad de la actividad
     * @param alreadyDone cuanto de lo pedido ya contaba y no se ha tocado; al desmarcar, lo que sigue hecho porque es
     *                    de un parte
     * @param draft       cuanto esta en un parte en borrador: ni se marca ni se desmarca, contara cuando se envie
     */
    public record Line(String activityCode, String activityName, WorkUnit unit, BigDecimal changed, BigDecimal alreadyDone, BigDecimal draft) {
    }
}
