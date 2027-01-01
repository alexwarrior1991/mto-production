package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.ActivityTarget;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkActivity;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository.DoneRow;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository.ProgressRow;

import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.BiFunction;
import java.util.stream.Collectors;

/**
 * Lo leido de una vez para medir el avance de un ambito, que {@link WorkReader} trae y que se reparte por vias o por
 * paquetes sin volver a la base.
 *
 * @param activities las activas, en el orden del catalogo
 * @param totals     lo que hay que hacer, por actividad, via y paquete
 * @param done       lo hecho, por actividad, via, paquete y dia
 * @param targets    los objetivos de cada actividad en los paquetes del ambito
 */
record WorkData(List<WorkActivity> activities, List<ProgressRow> totals, List<DoneRow> done, Map<UUID, List<ActivityTarget>> targets) {

    WorkProgress progress() {
        return progressOf(totals, done);
    }

    Map<WorkPlace, WorkProgress> byPackage() {
        return progressBy((executionPackageId, trackId) -> new WorkPlace(executionPackageId, null));
    }

    /**
     * Por via, con el paquete que dicen sus filas: un equipo que todavia no sabe el suyo es de la via igual. Lo que no es
     * de ninguna via va aparte, por su paquete.
     */
    Map<WorkPlace, WorkProgress> byTrack() {
        Map<Long, Long> packageOfTrack = new HashMap<>();
        totals.stream().filter(row -> row.trackId() != null && row.executionPackageId() != null)
                .forEach(row -> packageOfTrack.putIfAbsent(row.trackId(), row.executionPackageId()));
        return progressBy((executionPackageId, trackId) -> new WorkPlace(trackId == null ? executionPackageId : packageOfTrack.get(trackId), trackId));
    }

    private Map<WorkPlace, WorkProgress> progressBy(BiFunction<Long, Long, WorkPlace> place) {
        Map<WorkPlace, List<DoneRow>> doneByPlace = done.stream()
                .collect(Collectors.groupingBy(row -> place.apply(row.executionPackageId(), row.trackId())));
        Map<WorkPlace, WorkProgress> progress = new LinkedHashMap<>();
        totals.stream().collect(Collectors.groupingBy(row -> place.apply(row.executionPackageId(), row.trackId())))
                .forEach((where, own) -> progress.put(where, progressOf(own, doneByPlace.getOrDefault(where, List.of()))));
        return progress;
    }

    private WorkProgress progressOf(List<ProgressRow> ownTotals, List<DoneRow> ownDone) {
        Map<UUID, List<ProgressRow>> totalsByActivity = ownTotals.stream().collect(Collectors.groupingBy(ProgressRow::activityId));
        Map<UUID, List<DoneRow>> doneByActivity = ownDone.stream().collect(Collectors.groupingBy(DoneRow::activityId));
        return new WorkProgress(activities.stream()
                .map(activity -> new ActivityWork(activity, totalsByActivity.getOrDefault(activity.getId(), List.of()),
                        doneByActivity.getOrDefault(activity.getId(), List.of()), targets.getOrDefault(activity.getId(), List.of())))
                .toList());
    }
}
