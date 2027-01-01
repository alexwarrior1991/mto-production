package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.domain.model.PlannedProgress;
import com.alejandro.mtoproduction.domain.model.WeightedAverage;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkStage;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * El avance de un ambito a un dia, que es la unica cuenta del avance del servicio: la del resumen, la de cada via y la
 * del panel. Pondera cada actividad por su peso ({@code suma(peso x hecho/total) / suma(peso)}), y solo cuentan las que
 * tienen algo que hacer.
 *
 * @param activities las actividades activas del catalogo, en su orden, tambien las que aqui no tienen nada que hacer
 */
record WorkProgress(List<ActivityWork> activities) {

    List<ActivityWork> withWork() {
        return activities.stream().filter(ActivityWork::hasWork).toList();
    }

    /** De 0 a 1; nulo si no hay nada que hacer. */
    BigDecimal ratio(LocalDate at) {
        return average(activities, work -> work.ratio(at));
    }

    /** Lo que deberian llevar las que tienen objetivo; nulo si ninguna lo tiene. */
    BigDecimal plannedRatio(LocalDate at) {
        return average(planned(), work -> work.plannedRatio(at));
    }

    /** Lo real menos lo previsto, de las mismas actividades: las que tienen objetivo. Nulo si ninguna lo tiene. */
    BigDecimal gap(LocalDate at) {
        BigDecimal expected = plannedRatio(at);
        return expected == null ? null : average(planned(), work -> work.ratio(at)).subtract(expected);
    }

    PlannedProgress.Status status(LocalDate at) {
        return PlannedProgress.status(average(planned(), work -> work.ratio(at)), plannedRatio(at));
    }

    /** Si esta todo hecho: no lo que redondea al 100 %. */
    boolean isFinished(LocalDate at) {
        return activities.stream().allMatch(work -> work.isFinished(at));
    }

    boolean isStarted(LocalDate at) {
        return activities.stream().anyMatch(work -> work.done(at).signum() > 0);
    }

    /** Las fases con algo que hacer, en el orden de la obra. */
    Map<WorkStage, WorkProgress> byStage() {
        return withWork().stream().collect(Collectors.groupingBy(work -> work.activity().getStage(), () -> new EnumMap<>(WorkStage.class),
                Collectors.collectingAndThen(Collectors.toList(), WorkProgress::new)));
    }

    /** El primer dia en que se hizo algo que dice cuando. */
    Optional<LocalDate> firstDoneDay() {
        return activities.stream().map(ActivityWork::firstDoneDay).flatMap(Optional::stream).min(Comparator.naturalOrder());
    }

    Optional<LocalDate> plannedStart() {
        return activities.stream().flatMap(ActivityWork::plannedDays).min(Comparator.naturalOrder());
    }

    Optional<LocalDate> plannedEnd() {
        return activities.stream().flatMap(ActivityWork::plannedDays).max(Comparator.naturalOrder());
    }

    private List<ActivityWork> planned() {
        return activities.stream().filter(ActivityWork::isPlanned).toList();
    }

    private static BigDecimal average(List<ActivityWork> works, Function<ActivityWork, BigDecimal> value) {
        WeightedAverage average = new WeightedAverage();
        works.forEach(work -> average.add(work.activity().getWeight(), value.apply(work)));
        return average.value();
    }
}
