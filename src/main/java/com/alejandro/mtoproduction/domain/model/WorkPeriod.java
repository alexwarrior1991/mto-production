package com.alejandro.mtoproduction.domain.model;

import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.NavigableSet;
import java.util.Optional;
import java.util.TreeSet;
import java.util.stream.Stream;

/** Los dias que cuenta el panel, los dos incluidos. */
public record WorkPeriod(LocalDate from, LocalDate to) {

    /** Mas meses ya no se leen en una grafica, y un objetivo con el año mal escrito no la hace crecer sin fin. */
    public static final int MAX_YEARS = 10;

    /** Por que no es un periodo; vacio si lo es. */
    public Optional<String> violation() {
        if (to.isBefore(from)) {
            return Optional.of("the period ends (%s) before it starts (%s)".formatted(to, from));
        }
        if (to.isAfter(from.plusYears(MAX_YEARS))) {
            return Optional.of("the period is longer than %d years".formatted(MAX_YEARS));
        }
        return Optional.empty();
    }

    /** El de la obra entera, de su primer dia a su ultimo, sin pasar del tope. */
    public static WorkPeriod ofTheWorks(LocalDate first, LocalDate last) {
        LocalDate limit = first.plusYears(MAX_YEARS);
        return new WorkPeriod(first, last.isAfter(limit) ? limit : last);
    }

    /** El dia al que se cuenta lo hecho: el ultimo del periodo, u hoy si acaba despues. */
    public LocalDate asOf(LocalDate today) {
        return to.isAfter(today) ? today : to;
    }

    /** Los meses que ya han empezado al llegar a {@code asOf}; ninguno si el periodo empieza despues. */
    public List<YearMonth> monthsUntil(LocalDate asOf) {
        YearMonth last = YearMonth.from(asOf);
        return Stream.iterate(YearMonth.from(from), month -> !month.isAfter(last), month -> month.plusMonths(1)).toList();
    }

    /** Los dias en los que se mira la curva: la vispera, cada fin de mes, el ultimo y, si cae dentro, {@code asOf}. */
    public NavigableSet<LocalDate> milestones(LocalDate asOf) {
        NavigableSet<LocalDate> days = new TreeSet<>(List.of(from.minusDays(1), to));
        for (LocalDate end = YearMonth.from(from).atEndOfMonth(); end.isBefore(to); end = YearMonth.from(end).plusMonths(1).atEndOfMonth()) {
            days.add(end);
        }
        if (!asOf.isBefore(from) && !asOf.isAfter(to)) {
            days.add(asOf);
        }
        return days;
    }
}
