package com.alejandro.mtoproduction.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;

/**
 * Lo previsto, que es simple a proposito: una actividad tiene en un paquete un inicio y un fin, y a una fecha
 * deberia llevar hecha la parte proporcional de los dias pasados. Sin programa de obra ni dependencias.
 */
public final class PlannedProgress {

    /** Por debajo de esta diferencia entre lo real y lo previsto, la actividad va en plazo. */
    public static final BigDecimal TOLERANCE = new BigDecimal("0.02");

    private static final int SCALE = 4;

    private PlannedProgress() {
    }

    /** Como va lo real frente a lo previsto. */
    public enum Status {
        AHEAD,
        ON_TRACK,
        BEHIND
    }

    /**
     * La fraccion prevista a una fecha, de 0 a 1: 0 antes del inicio, 1 desde el fin, y entre medias los dias
     * transcurridos (contando el propio dia) sobre los dias del plazo (contando los dos extremos).
     */
    public static BigDecimal ratio(LocalDate plannedStart, LocalDate plannedEnd, LocalDate at) {
        if (at.isBefore(plannedStart)) {
            return BigDecimal.ZERO.setScale(SCALE);
        }
        if (!at.isBefore(plannedEnd)) {
            return BigDecimal.ONE.setScale(SCALE);
        }
        long span = ChronoUnit.DAYS.between(plannedStart, plannedEnd) + 1;
        long elapsed = ChronoUnit.DAYS.between(plannedStart, at) + 1;
        return BigDecimal.valueOf(elapsed).divide(BigDecimal.valueOf(span), SCALE, RoundingMode.HALF_UP);
    }

    /** Adelantada, en plazo o atrasada; nulo si no hay previsto con que comparar. */
    public static Status status(BigDecimal actualRatio, BigDecimal plannedRatio) {
        if (actualRatio == null || plannedRatio == null) {
            return null;
        }
        BigDecimal difference = actualRatio.subtract(plannedRatio);
        if (difference.compareTo(TOLERANCE) > 0) {
            return Status.AHEAD;
        }
        if (difference.compareTo(TOLERANCE.negate()) < 0) {
            return Status.BEHIND;
        }
        return Status.ON_TRACK;
    }

    /** {@code done / total}, de 0 a 1; nulo si no hay nada que hacer. */
    public static BigDecimal fraction(BigDecimal done, BigDecimal total) {
        if (total == null || total.signum() <= 0) {
            return null;
        }
        BigDecimal fraction = done.divide(total, SCALE, RoundingMode.HALF_UP);
        return fraction.compareTo(BigDecimal.ONE) > 0 ? BigDecimal.ONE.setScale(SCALE) : fraction;
    }
}
