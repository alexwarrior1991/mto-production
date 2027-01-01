package com.alejandro.mtoproduction.domain.model;

import java.math.BigDecimal;

/** Como va una actividad, dicho con una palabra: es lo que reparte el anillo del panel. En el orden en que se enseñan. */
public enum ActivitySituation {

    /** Esta toda hecha. */
    FINISHED,
    AHEAD,
    ON_TRACK,
    BEHIND,
    /** Segun lo previsto todavia no toca, y no se ha empezado. */
    NOT_DUE,
    /** No tiene objetivo con que compararla. */
    UNPLANNED;

    /**
     * @param total lo que hay que hacer, mayor que cero: lo que no tiene nada que hacer no tiene situacion
     * @param done  lo hecho; acabada es todo, no lo que redondea al 100 %
     */
    public static ActivitySituation of(BigDecimal total, BigDecimal done, BigDecimal plannedRatio) {
        if (done.compareTo(total) >= 0) {
            return FINISHED;
        }
        if (plannedRatio == null) {
            return UNPLANNED;
        }
        if (done.signum() == 0 && plannedRatio.signum() == 0) {
            return NOT_DUE;
        }
        return switch (PlannedProgress.status(PlannedProgress.fraction(done, total), plannedRatio)) {
            case AHEAD -> AHEAD;
            case ON_TRACK -> ON_TRACK;
            case BEHIND -> BEHIND;
        };
    }
}
