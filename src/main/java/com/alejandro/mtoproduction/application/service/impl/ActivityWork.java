package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.domain.model.PlannedProgress;
import com.alejandro.mtoproduction.domain.model.WeightedAverage;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.ActivityTarget;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkActivity;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository.DoneRow;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository.ProgressRow;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.NavigableMap;
import java.util.Optional;
import java.util.TreeMap;
import java.util.stream.Stream;

/**
 * Una actividad en un ambito (la obra, un paquete, una via): cuanto hay que hacer, lo hecho dia a dia y lo previsto.
 *
 * <p>Lo hecho sin fecha es lo puesto a mano ({@code progress_marking}): se sabe que esta hecho y no cuando se hizo, asi
 * que cuenta desde siempre.</p>
 */
final class ActivityWork {

    private static final int QUANTITY_SCALE = 3;

    private final WorkActivity activity;
    private final BigDecimal total;
    private final BigDecimal undated;
    /** Cuanto llevaba hecho al acabar cada dia en que se hizo algo, contando lo que no tiene fecha. */
    private final NavigableMap<LocalDate, BigDecimal> doneUntil = new TreeMap<>();
    private final List<PlannedWork> planned;

    /** Lo previsto en un paquete: cuanto hay que hacer en el, y de que dia a que dia. */
    private record PlannedWork(BigDecimal total, LocalDate start, LocalDate end) {

        private boolean hasWork() {
            return total.signum() > 0;
        }

        private BigDecimal ratio(LocalDate at) {
            return PlannedProgress.ratio(start, end, at);
        }
    }

    /** @param targets los objetivos de la actividad en los paquetes del ambito */
    ActivityWork(WorkActivity activity, List<ProgressRow> totals, List<DoneRow> done, List<ActivityTarget> targets) {
        this.activity = activity;
        this.total = totals.stream().map(ProgressRow::total).reduce(BigDecimal.ZERO, BigDecimal::add);
        this.undated = done.stream().filter(row -> row.date() == null).map(DoneRow::quantity).reduce(BigDecimal.ZERO, BigDecimal::add);
        accumulate(done);

        Map<Long, BigDecimal> totalByPackage = new HashMap<>();
        totals.forEach(row -> totalByPackage.merge(row.executionPackageId(), row.total(), BigDecimal::add));
        this.planned = targets.stream()
                .map(target -> new PlannedWork(totalByPackage.getOrDefault(target.getExecutionPackageId(), BigDecimal.ZERO),
                        target.getPlannedStart(), target.getPlannedEnd()))
                .toList();
    }

    private void accumulate(List<DoneRow> done) {
        done.stream().filter(row -> row.date() != null).forEach(row -> doneUntil.merge(row.date(), row.quantity(), BigDecimal::add));
        BigDecimal running = undated;
        for (Map.Entry<LocalDate, BigDecimal> day : doneUntil.entrySet()) {
            running = running.add(day.getValue());
            day.setValue(running);
        }
    }

    WorkActivity activity() {
        return activity;
    }

    boolean hasWork() {
        return total.signum() > 0;
    }

    boolean isPlanned() {
        return planned.stream().anyMatch(PlannedWork::hasWork);
    }

    BigDecimal total() {
        return total;
    }

    /** Lo hecho que no dice cuando. */
    BigDecimal undated() {
        return undated;
    }

    /** Lo hecho hasta ese dia, incluido. */
    BigDecimal done(LocalDate at) {
        Map.Entry<LocalDate, BigDecimal> last = doneUntil.floorEntry(at);
        return last == null ? undated : last.getValue();
    }

    /** Lo hecho entre dos dias, incluidos; lo que no tiene fecha no es de ninguno. */
    BigDecimal done(LocalDate from, LocalDate to) {
        return done(to).subtract(done(from.minusDays(1)));
    }

    boolean isFinished(LocalDate at) {
        return done(at).compareTo(total) >= 0;
    }

    /** De 0 a 1; nulo si no hay nada que hacer. */
    BigDecimal ratio(LocalDate at) {
        return PlannedProgress.fraction(done(at), total);
    }

    /** El previsto de su paquete o, si son varios, la media ponderada por lo que hay que hacer en cada uno; nulo sin objetivo. */
    BigDecimal plannedRatio(LocalDate at) {
        WeightedAverage average = new WeightedAverage();
        planned.forEach(part -> average.add(part.total(), part.ratio(at)));
        return average.value();
    }

    /** Lo que tocaba hacer entre dos dias, incluidos; nulo sin objetivo. */
    BigDecimal planned(LocalDate from, LocalDate to) {
        if (!isPlanned()) {
            return null;
        }
        return planned.stream()
                .map(part -> part.total().multiply(part.ratio(to).subtract(part.ratio(from.minusDays(1)))))
                .reduce(BigDecimal.ZERO, BigDecimal::add)
                .setScale(QUANTITY_SCALE, RoundingMode.HALF_UP);
    }

    /** Cuando empieza, segun sus objetivos, tambien los de un paquete donde todavia no hay nada que hacer. */
    Optional<LocalDate> plannedStart() {
        return planned.stream().map(PlannedWork::start).min(Comparator.naturalOrder());
    }

    Optional<LocalDate> plannedEnd() {
        return planned.stream().map(PlannedWork::end).max(Comparator.naturalOrder());
    }

    /** El primer dia en que se hizo algo que dice cuando. */
    Optional<LocalDate> firstDoneDay() {
        return doneUntil.isEmpty() ? Optional.empty() : Optional.of(doneUntil.firstKey());
    }

    /** El primer dia y el ultimo de cada objetivo donde hay algo que hacer. */
    Stream<LocalDate> plannedDays() {
        return planned.stream().filter(PlannedWork::hasWork).flatMap(part -> Stream.of(part.start(), part.end()));
    }
}
