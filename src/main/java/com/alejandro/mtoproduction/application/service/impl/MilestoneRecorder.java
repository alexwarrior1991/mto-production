package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.service.DomainEventPublisher;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReport;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.ProgressEntry;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkActivity;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository.ProgressRow;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Los hitos: una actividad que llega al 100 % en una via o en un paquete. Se miran al enviar un parte, solo
 * para las actividades y las vias que ese parte toca, y dentro de su transaccion.
 *
 * <p>Que un hito se publique <strong>una vez</strong> lo decide la base: la fila de
 * {@code progress_milestone} se inserta con {@code on conflict do nothing}, y solo quien la inserta publica.
 * Un hito alcanzado no se retira si despues aparece mas que hacer (un perfil nuevo en la via): se conto lo
 * que habia.</p>
 */
@Component
@RequiredArgsConstructor
class MilestoneRecorder {

    private final ProgressQueryRepository progressRepository;
    private final DomainEventPublisher events;

    /** @param entries las lineas del parte que se acaba de enviar */
    void record(DailyReport report, List<ProgressEntry> entries) {
        Map<UUID, WorkActivity> activities = new LinkedHashMap<>();
        Map<Long, Set<UUID>> touchedByTrack = new LinkedHashMap<>();
        for (ProgressEntry entry : entries) {
            Long trackId = entry.getElement() != null ? entry.getElement().getTrackId() : entry.getWireRun().getTrackId();
            activities.put(entry.getActivity().getId(), entry.getActivity());
            if (trackId != null) {
                touchedByTrack.computeIfAbsent(trackId, ignored -> new LinkedHashSet<>()).add(entry.getActivity().getId());
            }
        }
        if (activities.isEmpty()) {
            return;
        }
        // Antes de la primera cuenta: el segundo de dos envios a la vez espera aqui y ya ve el primero.
        progressRepository.lockMilestones(report.getExecutionPackageId());

        for (Map.Entry<Long, Set<UUID>> touched : touchedByTrack.entrySet()) {
            Long trackId = touched.getKey();
            for (ProgressRow row : progressRepository.findProgress(null, trackId)) {
                if (touched.getValue().contains(row.activityId()) && isComplete(row.total(), row.done())
                        && progressRepository.recordMilestone(ProductionEvents.SCOPE_TRACK, trackId, row.activityId(), report.getId())) {
                    events.publish(ProductionEvents.milestone(ProductionEvents.SCOPE_TRACK, trackId, row.executionPackageId(),
                            activities.get(row.activityId()), row.total(), report));
                }
            }
        }

        // El paquete: la suma de sus vias, por actividad.
        Long packageId = report.getExecutionPackageId();
        Map<UUID, BigDecimal[]> byActivity = new HashMap<>();
        for (ProgressRow row : progressRepository.findProgress(packageId, null)) {
            BigDecimal[] sums = byActivity.computeIfAbsent(row.activityId(), ignored -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
            sums[0] = sums[0].add(row.total());
            sums[1] = sums[1].add(row.done());
        }
        for (WorkActivity activity : activities.values()) {
            BigDecimal[] sums = byActivity.get(activity.getId());
            if (sums != null && isComplete(sums[0], sums[1])
                    && progressRepository.recordMilestone(ProductionEvents.SCOPE_PACKAGE, packageId, activity.getId(), report.getId())) {
                events.publish(ProductionEvents.milestone(ProductionEvents.SCOPE_PACKAGE, null, packageId, activity, sums[0], report));
            }
        }
    }

    private static boolean isComplete(BigDecimal total, BigDecimal done) {
        return total != null && total.signum() > 0 && done != null && done.compareTo(total) >= 0;
    }
}
