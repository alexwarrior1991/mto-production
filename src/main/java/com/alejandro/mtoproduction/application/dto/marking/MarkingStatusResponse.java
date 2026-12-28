package com.alejandro.mtoproduction.application.dto.marking;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkScope;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkStage;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;

import java.math.BigDecimal;
import java.util.List;

/**
 * Como esta cada actividad en unas vias de un paquete: lo que pinta la pantalla de marcar el avance a mano.
 *
 * @param activities             las actividades con algo que hacer, en el orden de la obra
 * @param tracksWithoutWireRuns  las vias con postes y sin ningun canton de catenaria: su tendido no se puede marcar
 *                               hasta darlos de alta
 */
public record MarkingStatusResponse(Long executionPackageId, List<Long> trackIds, List<Activity> activities, List<Long> tracksWithoutWireRuns) {

    /**
     * @param done    lo que cuenta: de partes enviados o aprobados, o puesto a mano
     * @param draft   lo que esta en un parte en borrador
     * @param manual  de lo que cuenta, cuanto se puso a mano
     * @param pending lo que falta: lo que marcaria ponerla al 100 %
     */
    public record Activity(String code, String name, WorkStage stage, WorkScope scope, WorkUnit unit, BigDecimal total, BigDecimal done,
                           BigDecimal draft, BigDecimal manual, BigDecimal pending, BigDecimal ratio) {
    }
}
