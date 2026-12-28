package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.progress.ActivityProgressResponse;
import com.alejandro.mtoproduction.application.dto.progress.ProgressSummaryResponse;
import com.alejandro.mtoproduction.application.dto.progress.TeamPerformanceResponse;
import com.alejandro.mtoproduction.application.dto.progress.TrackMapResponse;
import com.alejandro.mtoproduction.application.dto.progress.TrackProgressResponse;
import com.alejandro.mtoproduction.application.dto.progress.TrackProgressSummaryResponse;
import com.alejandro.mtoproduction.application.service.ProgressService;
import com.alejandro.mtoproduction.domain.model.PlannedProgress;
import com.alejandro.mtoproduction.domain.model.ReportRules;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.ActivityTarget;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireRun;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkActivity;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElement;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElementType;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ActivityTargetRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository.ProgressRow;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository.RecordedRow;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WireRunRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WorkActivityRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WorkElementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.LocalDate;
import com.alejandro.mtoproduction.application.dto.progress.StageProgressResponse;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkStage;
import java.util.EnumMap;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * El avance. Todas las cifras salen de las filas de {@link ProgressQueryRepository} (cuanto hay que hacer y
 * cuanto esta hecho de una actividad en una via de un paquete); aqui solo se suman y se ponderan.
 *
 * <p>El total pondera cada actividad por su peso: {@code suma(peso x hecho/total) / suma(peso)}, contando
 * solo las actividades que tienen algo que hacer.</p>
 */
@Service
@RequiredArgsConstructor
class ProgressServiceImpl implements ProgressService {

    private static final int SCALE = 4;

    private final ProgressQueryRepository progressRepository;
    private final WorkActivityRepository activityRepository;
    private final ActivityTargetRepository targetRepository;
    private final WorkElementRepository elementRepository;
    private final WireRunRepository wireRunRepository;
    private final TrackMapAssembler mapAssembler;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public ProgressSummaryResponse summary(Long executionPackageId) {
        LocalDate today = LocalDate.now(clock);
        List<ProgressRow> rows = progressRepository.findProgress(executionPackageId, null);
        Map<UUID, List<ActivityTarget>> targets = targetRepository.findAllWithActivity().stream()
                .filter(target -> executionPackageId == null || executionPackageId.equals(target.getExecutionPackageId()))
                .collect(Collectors.groupingBy(target -> target.getActivity().getId()));

        List<ActivityProgressResponse> activities = new ArrayList<>();
        Weighted actual = new Weighted();
        Weighted actualOfPlanned = new Weighted();
        Weighted planned = new Weighted();
        // Lo mismo fase a fase: [real, real de las que tienen previsto, previsto], y cuantas actividades entran.
        Map<WorkStage, Weighted[]> byStage = new EnumMap<>(WorkStage.class);
        Map<WorkStage, Integer> countByStage = new EnumMap<>(WorkStage.class);
        for (WorkActivity activity : activeActivities()) {
            List<ProgressRow> own = rows.stream().filter(row -> row.activityId().equals(activity.getId())).toList();
            BigDecimal total = sum(own, ProgressRow::total);
            BigDecimal done = sum(own, ProgressRow::done);
            BigDecimal ratio = PlannedProgress.fraction(done, total);

            // Lo previsto: el de su paquete, o la media de los de cada paquete ponderada por lo que hay que hacer en el.
            List<ActivityTarget> ownTargets = targets.getOrDefault(activity.getId(), List.of());
            Weighted plannedOfActivity = new Weighted();
            for (ActivityTarget target : ownTargets) {
                BigDecimal totalInPackage = sum(own.stream()
                        .filter(row -> target.getExecutionPackageId().equals(row.executionPackageId())).toList(), ProgressRow::total);
                plannedOfActivity.add(totalInPackage, PlannedProgress.ratio(target.getPlannedStart(), target.getPlannedEnd(), today));
            }
            BigDecimal plannedRatio = plannedOfActivity.value();
            activities.add(new ActivityProgressResponse(activity.getCode(), activity.getName(), activity.getSortOrder(), activity.getScope(),
                    WorkUnit.of(activity.getScope()), activity.getWeight(), total, done, total.subtract(done).max(BigDecimal.ZERO), ratio,
                    ownTargets.stream().map(ActivityTarget::getPlannedStart).min(Comparator.naturalOrder()).orElse(null),
                    ownTargets.stream().map(ActivityTarget::getPlannedEnd).max(Comparator.naturalOrder()).orElse(null),
                    plannedRatio, PlannedProgress.status(ratio, plannedRatio), activity.getStage()));
            if (ratio != null) {
                Weighted[] stage = byStage.computeIfAbsent(activity.getStage(), key -> new Weighted[]{new Weighted(), new Weighted(), new Weighted()});
                countByStage.merge(activity.getStage(), 1, Integer::sum);
                actual.add(activity.getWeight(), ratio);
                stage[0].add(activity.getWeight(), ratio);
                if (plannedRatio != null) {
                    actualOfPlanned.add(activity.getWeight(), ratio);
                    planned.add(activity.getWeight(), plannedRatio);
                    stage[1].add(activity.getWeight(), ratio);
                    stage[2].add(activity.getWeight(), plannedRatio);
                }
            }
        }
        List<StageProgressResponse> stages = new ArrayList<>();
        byStage.forEach((stage, weighted) -> stages.add(new StageProgressResponse(stage, weighted[0].value(), weighted[2].value(),
                PlannedProgress.status(weighted[1].value(), weighted[2].value()), countByStage.get(stage))));
        // El estado del total compara lo real y lo previsto de las mismas actividades: las que tienen previsto.
        return new ProgressSummaryResponse(executionPackageId, today, actual.value(), planned.value(),
                PlannedProgress.status(actualOfPlanned.value(), planned.value()), activities, stages);
    }

    @Override
    @Transactional(readOnly = true)
    public List<TrackProgressSummaryResponse> byTrack(Long executionPackageId, Long stationId) {
        List<TrackProgressSummaryResponse> all = byTrack(executionPackageId);
        if (stationId == null) {
            return all;
        }
        java.util.Set<Long> ofStation = new java.util.HashSet<>(elementRepository.findTrackIdsOfStation(stationId));
        return all.stream().filter(track -> ofStation.contains(track.trackId())).toList();
    }

    @Override
    @Transactional(readOnly = true)
    public List<TrackProgressSummaryResponse> byTrack(Long executionPackageId) {
        Map<UUID, WorkActivity> activities = activeActivities().stream().collect(Collectors.toMap(WorkActivity::getId, Function.identity(),
                (first, second) -> first, LinkedHashMap::new));
        Map<Long, List<ProgressRow>> byTrack = progressRepository.findProgress(executionPackageId, null).stream()
                .filter(row -> row.trackId() != null)
                .collect(Collectors.groupingBy(ProgressRow::trackId));
        return byTrack.entrySet().stream()
                .sorted(Map.Entry.comparingByKey())
                .map(entry -> {
                    Weighted ratio = new Weighted();
                    List<TrackProgressSummaryResponse.ActivityCount> counts = new ArrayList<>();
                    for (WorkActivity activity : activities.values()) {
                        List<ProgressRow> own = entry.getValue().stream().filter(row -> row.activityId().equals(activity.getId())).toList();
                        BigDecimal total = sum(own, ProgressRow::total);
                        if (total.signum() <= 0) {
                            continue;
                        }
                        BigDecimal done = sum(own, ProgressRow::done);
                        BigDecimal fraction = PlannedProgress.fraction(done, total);
                        ratio.add(activity.getWeight(), fraction);
                        counts.add(new TrackProgressSummaryResponse.ActivityCount(activity.getCode(), total, done, fraction));
                    }
                    Long packageId = entry.getValue().stream().map(ProgressRow::executionPackageId).filter(Objects::nonNull).findFirst()
                            .orElse(null);
                    return new TrackProgressSummaryResponse(entry.getKey(), packageId, ratio.value(), counts);
                })
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public TrackProgressResponse track(Long trackId) {
        List<WorkActivity> catalogue = activeActivities();
        List<ProgressRow> rows = progressRepository.findProgress(null, trackId);
        List<RecordedRow> recorded = progressRepository.findRecordedOnTrack(trackId);
        Map<String, RecordedRow> onElements = new HashMap<>();
        for (RecordedRow row : recorded) {
            if (row.elementId() != null) {
                onElements.put(row.activityId() + ":" + row.elementId(), row);
            }
        }

        Weighted ratio = new Weighted();
        List<TrackProgressResponse.Activity> activities = new ArrayList<>();
        for (WorkActivity activity : catalogue) {
            List<ProgressRow> own = rows.stream().filter(row -> row.activityId().equals(activity.getId())).toList();
            BigDecimal total = sum(own, ProgressRow::total);
            if (total.signum() <= 0) {
                continue;
            }
            BigDecimal done = sum(own, ProgressRow::done);
            BigDecimal fraction = PlannedProgress.fraction(done, total);
            ratio.add(activity.getWeight(), fraction);
            activities.add(new TrackProgressResponse.Activity(activity.getCode(), activity.getName(), activity.getScope(),
                    WorkUnit.of(activity.getScope()), total, done, fraction));
        }

        // En el orden fisico de la via; cada mensula y cada seccionador, detras de su poste.
        List<WorkElement> elements = elementRepository.findAllOfTrack(trackId).stream()
                .sorted(Comparator.comparing(WorkElement::getOrderInTrack, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(WorkElement::getKp, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(element -> rank(element.getType()))
                        .thenComparing(WorkElement::getCode)
                        .thenComparing(WorkElement::getId))
                .toList();
        List<TrackProgressResponse.Element> cells = new ArrayList<>();
        for (WorkElement element : elements) {
            Map<String, TrackProgressResponse.Cell> ofElement = new LinkedHashMap<>();
            boolean anything = false;
            for (WorkActivity activity : catalogue) {
                if (activity.getScope().elementType() != element.getType() || !element.admits(activity.getApplicability())) {
                    continue;
                }
                RecordedRow row = onElements.get(activity.getId() + ":" + element.getId());
                if (row == null) {
                    ofElement.put(activity.getCode(), new TrackProgressResponse.Cell(TrackProgressResponse.CellState.PENDING, null, null, null, null));
                } else {
                    anything = true;
                    ofElement.put(activity.getCode(), new TrackProgressResponse.Cell(
                            ReportRules.DRAFT.equals(row.reportStatus()) ? TrackProgressResponse.CellState.DRAFT : TrackProgressResponse.CellState.DONE,
                            row.reportId(), row.reportCode(), row.reportDate(), row.markingId()));
                }
            }
            // Lo retirado en el origen solo se ensena si se llego a registrar algo sobre el.
            if (element.isEnabled() || anything) {
                cells.add(new TrackProgressResponse.Element(element.getId(), element.getType(), element.getCode(), element.getKp(),
                        element.getOrderInTrack(), element.getParentSourceId(), element.getSourceEntityId(), element.isEnabled(), ofElement));
            }
        }

        Map<UUID, String> codes = catalogue.stream().collect(Collectors.toMap(WorkActivity::getId, WorkActivity::getCode));
        List<TrackProgressResponse.WireRun> runs = new ArrayList<>();
        for (WireRun run : wireRunRepository.findByTrackIdOrderByStartKpAscIdAsc(trackId)) {
            Map<String, TrackProgressResponse.Metres> metres = new LinkedHashMap<>();
            for (WorkActivity activity : catalogue) {
                // Solo lo que le aplica a su sistema: un tramo de rigida no lleva sustentador ni pendolas.
                if (!activity.appliesTo(run.getSystem())) {
                    continue;
                }
                BigDecimal done = BigDecimal.ZERO;
                BigDecimal draft = BigDecimal.ZERO;
                BigDecimal manual = BigDecimal.ZERO;
                for (RecordedRow row : recorded) {
                    if (run.getId().equals(row.wireRunId()) && activity.getId().equals(row.activityId())) {
                        if (ReportRules.DRAFT.equals(row.reportStatus())) {
                            draft = draft.add(row.quantity());
                        } else {
                            done = done.add(row.quantity());
                            if (row.markingId() != null) {
                                manual = manual.add(row.quantity());
                            }
                        }
                    }
                }
                metres.put(codes.get(activity.getId()), new TrackProgressResponse.Metres(done, draft, manual));
            }
            runs.add(new TrackProgressResponse.WireRun(run.getId(), run.getCode(), run.getStartKp(), run.getEndKp(), run.getLengthM(),
                    Boolean.TRUE.equals(run.getEnabled()), metres, run.getSystem()));
        }

        return new TrackProgressResponse(trackId, elementRepository.findExecutionPackageOfTrack(trackId).orElse(null), ratio.value(),
                activities, cells, runs);
    }

    @Override
    @Transactional(readOnly = true)
    public TrackMapResponse map(Long trackId) {
        return mapAssembler.assemble(trackId, activeActivities());
    }

    @Override
    @Transactional(readOnly = true)
    public List<TeamPerformanceResponse> byTeam(Long executionPackageId, LocalDate from, LocalDate to) {
        Map<UUID, WorkActivity> activities = activityRepository.findAll().stream()
                .collect(Collectors.toMap(WorkActivity::getId, Function.identity()));
        return progressRepository.findTeamPerformance(executionPackageId, from, to).stream()
                .sorted(Comparator.comparing(ProgressQueryRepository.TeamRow::teamCode)
                        .thenComparing(row -> activities.get(row.activityId()).getSortOrder()))
                .map(row -> {
                    WorkActivity activity = activities.get(row.activityId());
                    BigDecimal hours = row.personHours() == null ? BigDecimal.ZERO : row.personHours().setScale(2, RoundingMode.HALF_UP);
                    return new TeamPerformanceResponse(row.teamId(), row.teamCode(), row.teamName(), activity.getCode(), activity.getName(),
                            WorkUnit.of(activity.getScope()), row.quantity(), row.days(),
                            row.days() == 0 ? null : row.quantity().divide(BigDecimal.valueOf(row.days()), 3, RoundingMode.HALF_UP),
                            hours, hours.signum() <= 0 ? null : row.quantity().divide(hours, 3, RoundingMode.HALF_UP));
                })
                .toList();
    }

    private List<WorkActivity> activeActivities() {
        return activityRepository.findAllByOrderBySortOrderAscCodeAsc().stream()
                .filter(activity -> Boolean.TRUE.equals(activity.getActive()))
                .toList();
    }

    private static BigDecimal sum(List<ProgressRow> rows, Function<ProgressRow, BigDecimal> value) {
        return rows.stream().map(value).filter(Objects::nonNull).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Un poste antes que lo que cuelga de el. */
    private static int rank(WorkElementType type) {
        return switch (type) {
            case PROFILE -> 0;
            case CANTILEVER -> 1;
            case DISCONNECTOR -> 2;
            case SECTION_INSULATOR -> 3;
        };
    }

    /** Una media ponderada que no cuenta lo que no tiene peso; nula si no hay nada que promediar. */
    private static final class Weighted {
        private BigDecimal weights = BigDecimal.ZERO;
        private BigDecimal sum = BigDecimal.ZERO;

        void add(BigDecimal weight, BigDecimal value) {
            if (weight == null || weight.signum() <= 0 || value == null) {
                return;
            }
            weights = weights.add(weight);
            sum = sum.add(weight.multiply(value));
        }

        BigDecimal value() {
            return weights.signum() <= 0 ? null : sum.divide(weights, SCALE, RoundingMode.HALF_UP);
        }
    }
}
