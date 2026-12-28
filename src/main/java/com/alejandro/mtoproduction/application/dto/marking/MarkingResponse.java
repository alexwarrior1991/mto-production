package com.alejandro.mtoproduction.application.dto.marking;

import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Una marca a mano: que se marco, quien, cuando y con que nota. Deshacerla quita lo que quede de ella y la deja en
 * la lista, con quien la deshizo.
 *
 * @param trackIds          las vias en las que marco algo
 * @param elements          cuantas marcas puso sobre elementos (un poste con tres actividades son tres)
 * @param metres            cuantos metros marco sobre cantones
 * @param remainingElements las que siguen puestas: desmarcar algo suelto las quita de aqui
 */
public record MarkingResponse(
        UUID id,
        Long executionPackageId,
        List<Long> trackIds,
        List<Activity> activities,
        String notes,
        int elements,
        BigDecimal metres,
        int remainingElements,
        BigDecimal remainingMetres,
        Instant markedAt,
        String markedBy,
        Instant undoneAt,
        String undoneBy
) {

    public record Activity(String code, String name) {
    }
}
