package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.ActivityTarget;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkActivity;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ActivityTargetRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository.DoneRow;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository.ProgressRow;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WorkActivityRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/** Lee de la base lo que hace falta para medir el avance de un ambito. Corre en la transaccion de quien lo llama. */
@Component
@RequiredArgsConstructor
class WorkReader {

    private final ProgressQueryRepository progressRepository;
    private final WorkActivityRepository activityRepository;
    private final ActivityTargetRepository targetRepository;

    /** Como esta ahora, sin el dia de cada cosa: para decir solo cuanto lleva hoy. */
    WorkData current(Long executionPackageId, Long trackId) {
        List<ProgressRow> totals = progressRepository.findProgress(executionPackageId, trackId);
        List<DoneRow> done = totals.stream()
                .map(row -> new DoneRow(row.activityId(), row.trackId(), row.executionPackageId(), null, row.done()))
                .toList();
        return new WorkData(activeActivities(), totals, done, targets(executionPackageId, trackId, totals));
    }

    /** Con el dia de cada cosa. Un parte con la fecha adelantada cuenta ya, como en {@link #current}: es de hoy. */
    WorkData history(Long executionPackageId, Long trackId, LocalDate today) {
        List<ProgressRow> totals = progressRepository.findProgress(executionPackageId, trackId);
        List<DoneRow> done = progressRepository.findDone(executionPackageId, trackId).stream().map(row -> row.notAfter(today)).toList();
        return new WorkData(activeActivities(), totals, done, targets(executionPackageId, trackId, totals));
    }

    private List<WorkActivity> activeActivities() {
        return activityRepository.findAllByOrderBySortOrderAscCodeAsc().stream()
                .filter(activity -> Boolean.TRUE.equals(activity.getActive()))
                .toList();
    }

    /** Los del paquete; los de una via, los de su paquete; y sin ninguno de los dos, todos. */
    private Map<UUID, List<ActivityTarget>> targets(Long executionPackageId, Long trackId, List<ProgressRow> totals) {
        Set<Long> packages = totals.stream().map(ProgressRow::executionPackageId).collect(Collectors.toSet());
        return targetRepository.findAllWithActivity().stream()
                .filter(target -> executionPackageId != null ? executionPackageId.equals(target.getExecutionPackageId())
                        : trackId == null || packages.contains(target.getExecutionPackageId()))
                .collect(Collectors.groupingBy(target -> target.getActivity().getId()));
    }
}
