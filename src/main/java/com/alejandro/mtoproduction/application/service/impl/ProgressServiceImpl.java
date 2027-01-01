package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.progress.ActivityProgressResponse;
import com.alejandro.mtoproduction.application.dto.progress.ProgressSummaryResponse;
import com.alejandro.mtoproduction.application.dto.progress.StageProgressResponse;
import com.alejandro.mtoproduction.application.dto.progress.TeamPerformanceResponse;
import com.alejandro.mtoproduction.application.dto.progress.TrackMapResponse;
import com.alejandro.mtoproduction.application.dto.progress.TrackProgressResponse;
import com.alejandro.mtoproduction.application.dto.progress.TrackProgressSummaryResponse;
import com.alejandro.mtoproduction.application.service.ProgressService;
import com.alejandro.mtoproduction.domain.model.PlannedProgress;
import com.alejandro.mtoproduction.domain.model.ReportRules;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireRun;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkActivity;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElement;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElementType;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository;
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
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * El avance de hoy, en las formas en que se pide. Las cuentas son de {@link WorkProgress}, sobre las filas de
 * {@link ProgressQueryRepository} que lee {@link WorkReader}; aqui solo se les da la forma de cada respuesta.
 */
@Service
@RequiredArgsConstructor
class ProgressServiceImpl implements ProgressService {

    private final ProgressQueryRepository progressRepository;
    private final WorkActivityRepository activityRepository;
    private final WorkReader workReader;
    private final WorkElementRepository elementRepository;
    private final WireRunRepository wireRunRepository;
    private final TrackMapAssembler mapAssembler;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public ProgressSummaryResponse summary(Long executionPackageId) {
        LocalDate today = LocalDate.now(clock);
        WorkProgress progress = workReader.current(executionPackageId, null).progress();
        List<StageProgressResponse> stages = progress.byStage().entrySet().stream()
                .map(stage -> new StageProgressResponse(stage.getKey(), stage.getValue().ratio(today), stage.getValue().plannedRatio(today),
                        stage.getValue().status(today), stage.getValue().activities().size()))
                .toList();
        return new ProgressSummaryResponse(executionPackageId, today, progress.ratio(today), progress.plannedRatio(today),
                progress.status(today), progress.activities().stream().map(work -> activityProgress(work, today)).toList(), stages);
    }

    private static ActivityProgressResponse activityProgress(ActivityWork work, LocalDate today) {
        WorkActivity activity = work.activity();
        BigDecimal done = work.done(today);
        BigDecimal ratio = work.ratio(today);
        BigDecimal plannedRatio = work.plannedRatio(today);
        return new ActivityProgressResponse(activity.getCode(), activity.getName(), activity.getSortOrder(), activity.getScope(),
                WorkUnit.of(activity.getScope()), activity.getWeight(), work.total(), done, work.total().subtract(done).max(BigDecimal.ZERO), ratio,
                work.plannedStart().orElse(null), work.plannedEnd().orElse(null), plannedRatio, PlannedProgress.status(ratio, plannedRatio),
                activity.getStage());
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
        LocalDate today = LocalDate.now(clock);
        return workReader.current(executionPackageId, null).byTrack().entrySet().stream()
                .filter(track -> track.getKey().trackId() != null)
                .sorted(Comparator.comparing(track -> track.getKey().trackId()))
                .map(track -> new TrackProgressSummaryResponse(track.getKey().trackId(), track.getKey().executionPackageId(),
                        track.getValue().ratio(today), track.getValue().withWork().stream()
                        .map(work -> new TrackProgressSummaryResponse.ActivityCount(work.activity().getCode(), work.total(), work.done(today),
                                work.ratio(today)))
                        .toList()))
                .toList();
    }

    @Override
    @Transactional(readOnly = true)
    public TrackProgressResponse track(Long trackId) {
        LocalDate today = LocalDate.now(clock);
        WorkData data = workReader.current(null, trackId);
        WorkProgress progress = data.progress();
        List<WorkActivity> catalogue = data.activities();
        List<RecordedRow> recorded = progressRepository.findRecordedOnTrack(trackId);
        Map<String, RecordedRow> onElements = new HashMap<>();
        for (RecordedRow row : recorded) {
            if (row.elementId() != null) {
                onElements.put(row.activityId() + ":" + row.elementId(), row);
            }
        }

        List<TrackProgressResponse.Activity> activities = progress.withWork().stream()
                .map(work -> new TrackProgressResponse.Activity(work.activity().getCode(), work.activity().getName(), work.activity().getScope(),
                        WorkUnit.of(work.activity().getScope()), work.total(), work.done(today), work.ratio(today)))
                .toList();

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

        return new TrackProgressResponse(trackId, elementRepository.findExecutionPackageOfTrack(trackId).orElse(null), progress.ratio(today),
                activities, cells, runs);
    }

    @Override
    @Transactional(readOnly = true)
    public TrackMapResponse map(Long trackId) {
        return mapAssembler.assemble(trackId, workReader.current(null, trackId), LocalDate.now(clock));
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

    /** Un poste antes que lo que cuelga de el. */
    private static int rank(WorkElementType type) {
        return switch (type) {
            case PROFILE -> 0;
            case CANTILEVER -> 1;
            case DISCONNECTOR -> 2;
            case SECTION_INSULATOR -> 3;
        };
    }
}
