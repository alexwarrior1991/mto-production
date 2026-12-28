package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.common.PageResponse;
import com.alejandro.mtoproduction.application.dto.marking.MarkingRequest;
import com.alejandro.mtoproduction.application.dto.marking.MarkingResponse;
import com.alejandro.mtoproduction.application.dto.marking.MarkingResultResponse;
import com.alejandro.mtoproduction.application.dto.marking.MarkingStatusResponse;
import com.alejandro.mtoproduction.application.exception.NotFoundException;
import com.alejandro.mtoproduction.application.exception.ProgressRuleException;
import com.alejandro.mtoproduction.application.exception.ValidationException;
import com.alejandro.mtoproduction.application.mapper.PageMapper;
import com.alejandro.mtoproduction.application.service.ProgressMarkingService;
import com.alejandro.mtoproduction.configuration.AuditActorResolver;
import com.alejandro.mtoproduction.domain.model.PlannedProgress;
import com.alejandro.mtoproduction.domain.model.WireRunFill;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireRun;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireSystem;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkActivity;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElement;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressMarkingRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressMarkingRepository.ChangedRow;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressMarkingRepository.MarkingRow;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressMarkingRepository.RunMark;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressMarkingRepository.RunRow;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressMarkingRepository.Selection;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressMarkingRepository.StatusRow;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WireRunRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WorkActivityRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WorkElementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.time.Clock;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Marcar el avance a mano. Marcar solo rellena lo que falta y desmarcar solo quita lo puesto a mano, asi que pedir lo
 * mismo dos veces no hace nada la segunda: por eso no lleva {@code Idempotency-Key}.
 *
 * <p>Los elementos los resuelve una sentencia ({@code insert ... select ... on conflict do nothing}), sean cuantos
 * sean; los metros de un canton, con su fila bloqueada, como en un parte ({@link WireRunFill} dice que trozos
 * faltan). Marcar algo al 100 % apunta su hito sin publicarlo: ya estaba hecho antes, no es noticia.</p>
 */
@Service
@RequiredArgsConstructor
class ProgressMarkingServiceImpl implements ProgressMarkingService {

    private final ProgressMarkingRepository repository;
    private final WorkActivityRepository activityRepository;
    private final WorkElementRepository elementRepository;
    private final WireRunRepository wireRunRepository;
    private final MilestoneRecorder milestones;
    private final Clock clock;

    @Override
    @Transactional(readOnly = true)
    public MarkingStatusResponse status(Long executionPackageId, List<Long> trackIds) {
        List<Long> tracks = trackIds == null ? List.of() : trackIds.stream().filter(Objects::nonNull).distinct().toList();
        List<WorkActivity> catalogue = catalogue().stream().filter(activity -> Boolean.TRUE.equals(activity.getActive())).toList();
        List<UUID> ids = catalogue.stream().map(WorkActivity::getId).toList();
        List<UUID> runs = repository.findWireRuns(executionPackageId, tracks, null, false).stream().map(RunRow::id).toList();
        Map<UUID, StatusRow> rows = byActivity(repository.statusOfElements(new Selection(executionPackageId, tracks, ids, null)),
                repository.statusOfWireRuns(ids, runs));
        return new MarkingStatusResponse(executionPackageId, tracks, catalogue.stream()
                .filter(activity -> rows.containsKey(activity.getId()))
                .map(activity -> {
                    StatusRow row = rows.get(activity.getId());
                    return new MarkingStatusResponse.Activity(activity.getCode(), activity.getName(), activity.getStage(), activity.getScope(),
                            WorkUnit.of(activity.getScope()), row.total(), row.done(), row.draft(), row.manual(),
                            row.total().subtract(row.done()).subtract(row.draft()).max(BigDecimal.ZERO),
                            PlannedProgress.fraction(row.done(), row.total()));
                })
                .toList(), repository.findTracksWithoutWireRuns(executionPackageId, tracks));
    }

    @Override
    @Transactional
    public MarkingResultResponse mark(MarkingRequest request) {
        List<WorkActivity> activities = activitiesOf(request);
        boolean stretch = requireStretch(request);
        boolean selected = stretch || !request.elementIds().isEmpty() || !request.wireRunIds().isEmpty();
        List<WorkActivity> onElements = activities.stream().filter(activity -> !activity.getScope().isWireRun()).toList();
        List<WorkActivity> onWireRuns = activities.stream().filter(activity -> activity.getScope().isWireRun()).toList();
        if (selected) {
            // Una actividad sin su seleccion marcaria la via entera: con algo elegido, cada una dice sobre que.
            requireSelection(onElements, !request.elementIds().isEmpty(), "elementIds");
            requireSelection(onWireRuns, !request.wireRunIds().isEmpty() || stretch, "wireRunIds, or fromKp and toKp");
        }
        long packageId = request.executionPackageId();
        requireOfPackage(packageId, request.elementIds());

        repository.lockMarkings(packageId);
        String actor = AuditActorResolver.currentActor();
        UUID marking = repository.create(packageId, normalize(request.notes()), actor);
        Selection selection = new Selection(packageId, request.trackIds(), ids(onElements), selected ? request.elementIds() : null);
        List<ChangedRow> marked = new ArrayList<>();
        if (!onElements.isEmpty()) {
            marked.addAll(repository.markElements(marking, selection, actor));
        }
        List<RunRow> runs = List.of();
        if (!onWireRuns.isEmpty()) {
            runs = repository.findWireRuns(packageId, request.trackIds(), request.wireRunIds().isEmpty() ? null : request.wireRunIds(), true);
            requireFound(request, runs);
            marked.addAll(markWireRuns(marking, onWireRuns, runs, request, actor));
        }
        List<MarkingResultResponse.Line> lines = lines(activities, marked, selection, ids(onWireRuns), runs.stream().map(RunRow::id).toList(), true);
        if (marked.isEmpty()) {
            // Nada que marcar: ya estaba. No se deja una marca vacia en la lista.
            repository.discard(marking);
            return new MarkingResultResponse(null, lines);
        }
        Set<UUID> touched = marked.stream().map(ChangedRow::activityId).collect(Collectors.toSet());
        Set<UUID> wiring = Set.copyOf(ids(onWireRuns));
        repository.complete(marking, marked.stream().map(ChangedRow::trackId).filter(Objects::nonNull).distinct().sorted().toList(),
                activities.stream().filter(activity -> touched.contains(activity.getId())).map(WorkActivity::getCode).toList(),
                sum(marked.stream().filter(row -> !wiring.contains(row.activityId())).toList()).intValueExact(),
                sum(marked.stream().filter(row -> wiring.contains(row.activityId())).toList()));
        milestones.recordManual(packageId, touched);
        return new MarkingResultResponse(marking, lines);
    }

    @Override
    @Transactional
    public MarkingResultResponse clear(MarkingRequest request) {
        List<WorkActivity> activities = activitiesOf(request);
        if (request.fromKp() != null || request.toKp() != null) {
            throw new ValidationException("What was marked by hand on a wire run is cleared whole, not between two kp");
        }
        List<WorkActivity> onElements = activities.stream().filter(activity -> !activity.getScope().isWireRun()).toList();
        List<WorkActivity> onWireRuns = activities.stream().filter(activity -> activity.getScope().isWireRun()).toList();
        requireSelection(onElements, !request.elementIds().isEmpty(), "elementIds");
        requireSelection(onWireRuns, !request.wireRunIds().isEmpty(), "wireRunIds");
        long packageId = request.executionPackageId();
        requireOfPackage(packageId, request.elementIds());
        requireWireRunsOfPackage(packageId, request.wireRunIds());

        repository.lockMarkings(packageId);
        Selection selection = new Selection(packageId, request.trackIds(), ids(onElements), request.elementIds());
        List<ChangedRow> cleared = new ArrayList<>();
        if (!onElements.isEmpty()) {
            cleared.addAll(repository.clearElements(selection));
        }
        if (!onWireRuns.isEmpty()) {
            cleared.addAll(repository.clearWireRuns(ids(onWireRuns), request.wireRunIds()));
        }
        milestones.forgetManual(packageId, cleared.stream().map(ChangedRow::activityId).collect(Collectors.toSet()));
        return new MarkingResultResponse(null, lines(activities, cleared, selection, ids(onWireRuns), request.wireRunIds(), false));
    }

    @Override
    @Transactional(readOnly = true)
    public PageResponse<MarkingResponse> findAll(Long executionPackageId, Pageable pageable) {
        Map<String, String> names = names();
        return PageMapper.toPageResponse(new PageImpl<>(repository.findMarkings(executionPackageId, pageable.getPageSize(), pageable.getOffset()),
                pageable, repository.countMarkings(executionPackageId)), row -> toResponse(row, names));
    }

    @Override
    @Transactional
    public MarkingResponse undo(UUID id) {
        MarkingRow marking = marking(id);
        repository.lockMarkings(marking.executionPackageId());
        if (repository.markUndone(id, clock.instant(), AuditActorResolver.currentActor()) == 0) {
            throw new ProgressRuleException("This marking is already undone");
        }
        milestones.forgetManual(marking.executionPackageId(), Set.copyOf(repository.removeEntriesOf(id)));
        return toResponse(marking(id), names());
    }

    // ------------------------------------------------------------------------------------------------

    /** Los metros que faltan de cada actividad en cada canton al que aplica, ya bloqueados. */
    private List<ChangedRow> markWireRuns(UUID marking, List<WorkActivity> activities, List<RunRow> runs, MarkingRequest request, String actor) {
        List<UUID> activityIds = ids(activities);
        Map<String, List<WireRunFill.Recorded>> recorded = repository.findRunEntries(activityIds, runs.stream().map(RunRow::id).toList()).stream()
                .collect(Collectors.groupingBy(row -> row.activityId() + ":" + row.wireRunId(),
                        Collectors.mapping(row -> new WireRunFill.Recorded(row.quantity(), row.fromKp(), row.toKp()), Collectors.toList())));
        List<RunMark> marks = new ArrayList<>();
        List<ChangedRow> changed = new ArrayList<>();
        for (WorkActivity activity : activities) {
            for (RunRow run : runs) {
                if (!activity.appliesTo(WireSystem.valueOf(run.system()))) {
                    continue;
                }
                for (WireRunFill.Piece piece : WireRunFill.missing(new WireRunFill.Run(run.startKp(), run.endKp(), run.lengthM()),
                        recorded.getOrDefault(activity.getId() + ":" + run.id(), List.of()), request.fromKp(), request.toKp())) {
                    marks.add(new RunMark(activity.getId(), run.id(), piece.metres(), piece.fromKp(), piece.toKp()));
                    changed.add(new ChangedRow(activity.getId(), run.trackId(), piece.metres()));
                }
            }
        }
        repository.markWireRuns(marking, marks, actor);
        return changed;
    }

    /** Lo que se hizo de cada actividad pedida, con lo que habia y no se ha tocado: se mira despues de escribir. */
    private List<MarkingResultResponse.Line> lines(List<WorkActivity> activities, List<ChangedRow> changed, Selection selection,
                                                   List<UUID> wiring, List<UUID> wireRunIds, boolean added) {
        Map<UUID, StatusRow> after = byActivity(selection.activityIds().isEmpty() ? List.of() : repository.statusOfElements(selection),
                wiring.isEmpty() ? List.of() : repository.statusOfWireRuns(wiring, wireRunIds));
        return activities.stream().map(activity -> {
            BigDecimal moved = sum(changed.stream().filter(row -> row.activityId().equals(activity.getId())).toList());
            StatusRow row = after.get(activity.getId());
            BigDecimal done = row == null ? BigDecimal.ZERO : row.done();
            return new MarkingResultResponse.Line(activity.getCode(), activity.getName(), WorkUnit.of(activity.getScope()), moved,
                    added ? done.subtract(moved) : done, row == null ? BigDecimal.ZERO : row.draft());
        }).toList();
    }

    /** Las actividades pedidas, en el orden de la obra; todas existen y estan activas. */
    private List<WorkActivity> activitiesOf(MarkingRequest request) {
        Map<String, WorkActivity> catalogue = catalogue().stream().collect(Collectors.toMap(WorkActivity::getCode, Function.identity()));
        return request.activityCodes().stream()
                .map(code -> code.trim().toUpperCase(Locale.ROOT))
                .distinct()
                .map(code -> {
                    WorkActivity activity = catalogue.get(code);
                    if (activity == null) {
                        throw new NotFoundException("Activity", "Activity with code %s was not found".formatted(code));
                    }
                    if (!Boolean.TRUE.equals(activity.getActive())) {
                        throw new ValidationException("Activity %s is not active: nothing is recorded on it".formatted(code));
                    }
                    return activity;
                })
                .sorted(Comparator.comparing(WorkActivity::getSortOrder).thenComparing(WorkActivity::getCode))
                .toList();
    }

    private static boolean requireStretch(MarkingRequest request) {
        if ((request.fromKp() == null) != (request.toKp() == null)) {
            throw new ValidationException("Say both kp of the stretch (fromKp, toKp), or neither");
        }
        if (request.fromKp() != null && request.fromKp().compareTo(request.toKp()) == 0) {
            throw new ValidationException("The stretch needs two different kp (fromKp, toKp)");
        }
        return request.fromKp() != null;
    }

    private static void requireSelection(List<WorkActivity> activities, boolean selected, String how) {
        if (!activities.isEmpty() && !selected) {
            throw new ValidationException("Say what %s is about (%s)".formatted(activities.getFirst().getCode(), how));
        }
    }

    private void requireOfPackage(long executionPackageId, List<UUID> elementIds) {
        if (elementIds.isEmpty()) {
            return;
        }
        Map<UUID, WorkElement> found = elementRepository.findAllById(elementIds).stream()
                .collect(Collectors.toMap(WorkElement::getId, Function.identity()));
        for (UUID id : elementIds) {
            WorkElement element = found.get(id);
            if (element == null) {
                throw new NotFoundException("Work element", id);
            }
            if (!Long.valueOf(executionPackageId).equals(element.getExecutionPackageId())) {
                throw new ValidationException("%s is not of execution package %d".formatted(element.getCode(), executionPackageId));
            }
        }
    }

    /** Los cantones que se dijeron estan todos: activos, del paquete y, si se dijeron vias, de ellas. */
    private void requireFound(MarkingRequest request, List<RunRow> runs) {
        Set<UUID> found = runs.stream().map(RunRow::id).collect(Collectors.toSet());
        for (UUID id : request.wireRunIds()) {
            if (!found.contains(id)) {
                WireRun run = wireRunRepository.findById(id).orElseThrow(() -> new NotFoundException("Wire run", id));
                throw new ValidationException("Wire run %s is disabled, or not of those tracks of execution package %d".formatted(run.getCode(),
                        request.executionPackageId()));
            }
        }
    }

    private void requireWireRunsOfPackage(long executionPackageId, List<UUID> wireRunIds) {
        Map<Long, Long> packages = new HashMap<>();
        for (UUID id : wireRunIds) {
            WireRun run = wireRunRepository.findById(id).orElseThrow(() -> new NotFoundException("Wire run", id));
            Long own = packages.computeIfAbsent(run.getTrackId(), track -> elementRepository.findExecutionPackageOfTrack(track).orElse(null));
            if (!Long.valueOf(executionPackageId).equals(own)) {
                throw new ValidationException("Wire run %s is not of execution package %d".formatted(run.getCode(), executionPackageId));
            }
        }
    }

    private MarkingRow marking(UUID id) {
        return repository.findMarking(id).orElseThrow(() -> new NotFoundException("Progress marking", id));
    }

    private List<WorkActivity> catalogue() {
        return activityRepository.findAllByOrderBySortOrderAscCodeAsc();
    }

    private Map<String, String> names() {
        return catalogue().stream().collect(Collectors.toMap(WorkActivity::getCode, WorkActivity::getName));
    }

    private static MarkingResponse toResponse(MarkingRow row, Map<String, String> names) {
        return new MarkingResponse(row.id(), row.executionPackageId(), row.trackIds(),
                row.activityCodes().stream().map(code -> new MarkingResponse.Activity(code, names.getOrDefault(code, code))).toList(),
                row.notes(), row.elements(), row.metres(), row.remainingElements(), row.remainingMetres(), row.createdAt(), row.createdBy(),
                row.undoneAt(), row.undoneBy());
    }

    private static Map<UUID, StatusRow> byActivity(List<StatusRow> elements, List<StatusRow> wireRuns) {
        Map<UUID, StatusRow> rows = new HashMap<>();
        elements.forEach(row -> rows.put(row.activityId(), row));
        wireRuns.forEach(row -> rows.put(row.activityId(), row));
        return rows;
    }

    private static List<UUID> ids(List<WorkActivity> activities) {
        return activities.stream().map(WorkActivity::getId).toList();
    }

    private static BigDecimal sum(List<ChangedRow> rows) {
        return rows.stream().map(ChangedRow::quantity).reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    private static String normalize(String text) {
        return text == null || text.isBlank() ? null : text.trim();
    }
}
