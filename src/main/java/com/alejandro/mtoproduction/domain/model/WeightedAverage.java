package com.alejandro.mtoproduction.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;

/** Una media ponderada que no cuenta lo que no tiene peso ni valor: asi se junta el avance de varias actividades. */
public final class WeightedAverage {

    private static final int SCALE = 4;

    private BigDecimal weights = BigDecimal.ZERO;
    private BigDecimal sum = BigDecimal.ZERO;

    public void add(BigDecimal weight, BigDecimal value) {
        if (weight == null || weight.signum() <= 0 || value == null) {
            return;
        }
        weights = weights.add(weight);
        sum = sum.add(weight.multiply(value));
    }

    /** Nula si no hay nada que promediar. */
    public BigDecimal value() {
        return weights.signum() <= 0 ? null : sum.divide(weights, SCALE, RoundingMode.HALF_UP);
    }
}
