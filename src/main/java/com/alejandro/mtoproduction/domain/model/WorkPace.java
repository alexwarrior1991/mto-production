package com.alejandro.mtoproduction.domain.model;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Optional;

/**
 * A que ritmo avanza la obra: lo ganado en los ultimos dias, llevado a un mes, y cuando acabaria a ese paso. Es una
 * regla de tres, no un programa: dice hacia donde va, no cuando acabara.
 *
 * @param ratioPerMonth lo que gana en treinta dias, de 0 a 1; negativo si algo se quito
 * @param days          de cuantos dias sale
 * @param expectedEnd   nulo si ya esta acabada, si no avanza o si a ese paso no se acaba en {@link #MAX_YEARS} años
 */
public record WorkPace(BigDecimal ratioPerMonth, int days, LocalDate expectedEnd) {

    /** Los dias que se miran: bastantes para que una semana mala no lo mueva, y pocos para que diga como va ahora. */
    public static final int WINDOW_DAYS = 90;

    /** Mas alla, la cuenta ya no dice nada. */
    public static final int MAX_YEARS = 20;

    private static final int SCALE = 4;
    private static final BigDecimal DAYS_PER_MONTH = BigDecimal.valueOf(30);

    /**
     * @param before lo que llevaba {@code days} dias antes
     * @param now    lo que lleva a {@code asOf}
     * @return vacio si no hay de que sacar un ritmo
     */
    public static Optional<WorkPace> of(BigDecimal before, BigDecimal now, LocalDate asOf, int days) {
        if (before == null || now == null || days <= 0) {
            return Optional.empty();
        }
        BigDecimal gained = now.subtract(before);
        BigDecimal perMonth = gained.multiply(DAYS_PER_MONTH).divide(BigDecimal.valueOf(days), SCALE, RoundingMode.HALF_UP);
        return Optional.of(new WorkPace(perMonth, days, expectedEnd(gained, now, asOf, days)));
    }

    private static LocalDate expectedEnd(BigDecimal gained, BigDecimal now, LocalDate asOf, int days) {
        BigDecimal remaining = BigDecimal.ONE.subtract(now);
        if (gained.signum() <= 0 || remaining.signum() <= 0) {
            return null;
        }
        long daysLeft = remaining.multiply(BigDecimal.valueOf(days)).divide(gained, 0, RoundingMode.CEILING).longValueExact();
        LocalDate end = asOf.plusDays(daysLeft);
        return end.isAfter(asOf.plusYears(MAX_YEARS)) ? null : end;
    }
}
