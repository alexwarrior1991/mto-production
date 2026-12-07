package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.progress.TrackMapResponse;
import com.alejandro.mtoproduction.domain.model.PlannedProgress;
import com.alejandro.mtoproduction.domain.model.ReportRules;
import com.alejandro.mtoproduction.domain.model.TrackMapLayout;
import com.alejandro.mtoproduction.domain.model.TrackMapLayout.State;
import com.alejandro.mtoproduction.domain.model.WireRunPlanner;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireRun;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkActivity;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElement;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElementType;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkStage;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository.ProgressRow;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository.RecordedRow;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WireRunRepository;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.WorkElementRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.function.Function;

/**
 * Arma el mapa de produccion de una via con cuatro lecturas (el avance agregado, lo registrado, los elementos y
 * los cantones), sea cual sea el numero de postes: nada se pregunta poste a poste.
 *
 * <p>Que le aplica a cada elemento lo dice {@link WorkElement#admits}, la misma regla con la que se registra y
 * con la que se cuenta. Un elemento o un canton retirado solo sale si se llego a registrar algo sobre el.</p>
 */
@Component
@RequiredArgsConstructor
class TrackMapAssembler {

    private static final int SCALE = 4;
    private static final BigDecimal[] NO_METRES = {BigDecimal.ZERO, BigDecimal.ZERO};

    private final ProgressQueryRepository progressRepository;
    private final WorkElementRepository elementRepository;
    private final WireRunRepository wireRunRepository;

    /** @param catalogue las actividades activas, en el orden de la obra */
    TrackMapResponse assemble(Long trackId, List<WorkActivity> catalogue) {
        List<ProgressRow> rows = progressRepository.findProgress(null, trackId);
        List<RecordedRow> recorded = progressRepository.findRecordedOnTrack(trackId);
        Map<String, Boolean> counted = new HashMap<>();
        for (RecordedRow row : recorded) {
            if (row.elementId() != null) {
                counted.merge(row.activityId() + ":" + row.elementId(), !ReportRules.DRAFT.equals(row.reportStatus()), Boolean::logicalOr);
            }
        }

        List<WorkElement> elements = elementRepository.findAllOfTrack(trackId);
        Map<Long, List<WorkElement>> cantileversOfPole = new HashMap<>();
        for (WorkElement element : elements) {
            if (element.getType() == WorkElementType.CANTILEVER && element.getParentSourceId() != null) {
                cantileversOfPole.computeIfAbsent(element.getParentSourceId(), key -> new ArrayList<>()).add(element);
            }
        }

        List<WorkElement> shownPoles = new ArrayList<>();
        List<TrackMapResponse.Pole> poles = new ArrayList<>();
        elements.stream()
                .filter(element -> element.getType() == WorkElementType.PROFILE)
                .sorted(Comparator.comparing(WorkElement::getOrderInTrack, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(WorkElement::getKp, Comparator.nullsLast(Comparator.naturalOrder()))
                        .thenComparing(WorkElement::getCode)
                        .thenComparing(WorkElement::getId))
                .forEach(profile -> {
                    Map<WorkStage, Tally> tallies = new EnumMap<>(WorkStage.class);
                    tally(tallies, profile, catalogue, counted);
                    List<WorkElement> cantilevers = cantileversOfPole.getOrDefault(profile.getSourceEntityId(), List.of()).stream()
                            .filter(cantilever -> cantilever.isEnabled() || recordedOn(cantilever, catalogue, counted))
                            .sorted(Comparator.comparing(WorkElement::getSourceEntityId).thenComparing(WorkElement::getId))
                            .toList();
                    List<TrackMapResponse.Cantilever> cantileverParts = new ArrayList<>();
                    for (WorkElement cantilever : cantilevers) {
                        tally(tallies, cantilever, catalogue, counted);
                        // Cada mensula, ademas, con lo suyo: una doble o una triple se dibujan una a una.
                        Map<WorkStage, Tally> own = new EnumMap<>(WorkStage.class);
                        tally(own, cantilever, catalogue, counted);
                        Tally ownTally = own.get(WorkStage.CANTILEVER);
                        cantileverParts.add(new TrackMapResponse.Cantilever(cantilever.getId(), cantilever.getCode(), cantilever.isEnabled(),
                                ownTally == null ? null : ownTally.part()));
                    }
                    boolean anything = tallies.values().stream().anyMatch(Tally::started);
                    if (!profile.isEnabled() && !anything) {
                        return;
                    }
                    Map<WorkStage, TrackMapResponse.Part> parts = new EnumMap<>(WorkStage.class);
                    tallies.forEach((stage, tally) -> parts.put(stage, tally.part()));
                    shownPoles.add(profile);
                    poles.add(new TrackMapResponse.Pole(profile.getId(), profile.getCode(), profile.getKp(), profile.isEnabled(),
                            WireRunPlanner.isCatenaryTermination(profile.getAnchorageCodes()), profile.isHasPortal(), cantilevers.size(),
                            TrackMapLayout.worst(parts.values().stream().map(TrackMapResponse.Part::state).toList()), parts,
                            List.copyOf(cantileverParts), profile.isRigid()));
                });

        List<BigDecimal> poleKps = shownPoles.stream().map(WorkElement::getKp).toList();
        Map<Long, Integer> poleIndex = new HashMap<>();
        for (int index = 0; index < shownPoles.size(); index++) {
            poleIndex.put(shownPoles.get(index).getSourceEntityId(), index);
        }

        Map<UUID, List<Coverage>> coverageOf = new HashMap<>();
        Map<UUID, WireRun> runsById = new HashMap<>();
        List<TrackMapResponse.WireRun> wireRuns = wireRuns(trackId, catalogue, recorded, poleKps, coverageOf, runsById);
        return new TrackMapResponse(trackId, elementRepository.findExecutionPackageOfTrack(trackId).orElse(null),
                ratio(rows, catalogue, null), stages(rows, catalogue), poles, spans(shownPoles, wireRuns, coverageOf, runsById),
                devices(elements, catalogue, counted, shownPoles, poleIndex, poleKps), wireRuns);
    }

    /** Suma en la fase de cada actividad lo que le aplica a un elemento, lo que cuenta y lo que esta en un borrador. */
    private static void tally(Map<WorkStage, Tally> tallies, WorkElement element, List<WorkActivity> catalogue, Map<String, Boolean> counted) {
        for (WorkActivity activity : catalogue) {
            if (activity.getScope().elementType() != element.getType() || !element.admits(activity.getApplicability())) {
                continue;
            }
            Boolean counts = counted.get(activity.getId() + ":" + element.getId());
            // Lo retirado en el origen ya no hay que hacerlo: solo suma lo que se llego a registrar sobre ello.
            if (!element.isEnabled() && counts == null) {
                continue;
            }
            tallies.computeIfAbsent(activity.getStage(), stage -> new Tally()).add(activity.getName(), counts);
        }
    }

    private static boolean recordedOn(WorkElement element, List<WorkActivity> catalogue, Map<String, Boolean> counted) {
        return catalogue.stream().anyMatch(activity -> counted.containsKey(activity.getId() + ":" + element.getId()));
    }

    private static List<TrackMapResponse.Device> devices(List<WorkElement> elements, List<WorkActivity> catalogue, Map<String, Boolean> counted,
                                                         List<WorkElement> shownPoles, Map<Long, Integer> poleIndex, List<BigDecimal> poleKps) {
        List<TrackMapResponse.Device> devices = new ArrayList<>();
        for (WorkElement element : elements) {
            if (element.getType() != WorkElementType.DISCONNECTOR && element.getType() != WorkElementType.SECTION_INSULATOR) {
                continue;
            }
            Map<WorkStage, Tally> tallies = new EnumMap<>(WorkStage.class);
            tally(tallies, element, catalogue, counted);
            Tally tally = tallies.values().stream().findFirst().orElse(null);
            if (!element.isEnabled() && (tally == null || !tally.started())) {
                continue;
            }
            // Un seccionador en un poste se dibuja en su poste; lo demas, donde cae su kp.
            Integer pole = element.getType() == WorkElementType.DISCONNECTOR && element.getParentSourceId() != null
                    ? poleIndex.get(element.getParentSourceId()) : null;
            BigDecimal position = pole != null
                    ? BigDecimal.valueOf(pole).setScale(3, RoundingMode.HALF_UP)
                    : TrackMapLayout.position(poleKps, element.getKp());
            devices.add(new TrackMapResponse.Device(element.getId(), element.getType(), element.getCode(), element.getKp(), position,
                    pole == null ? null : shownPoles.get(pole).getId(), element.isEnabled(), tally == null ? null : tally.part()));
        }
        devices.sort(Comparator.comparing(TrackMapResponse.Device::position, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(device -> device.type().ordinal())
                .thenComparing(TrackMapResponse.Device::code)
                .thenComparing(TrackMapResponse.Device::id));
        return devices;
    }

    private List<TrackMapResponse.WireRun> wireRuns(Long trackId, List<WorkActivity> catalogue, List<RecordedRow> recorded,
                                                    List<BigDecimal> poleKps, Map<UUID, List<Coverage>> coverageOf,
                                                    Map<UUID, WireRun> runsById) {
        List<WorkActivity> wiring = catalogue.stream().filter(activity -> activity.getScope().isWireRun()).toList();
        // Los metros de cada canton y actividad, de una pasada: los que cuentan y los de un borrador.
        Map<String, BigDecimal[]> metresOf = new HashMap<>();
        Map<String, Stretches> stretchesOf = new HashMap<>();
        for (RecordedRow row : recorded) {
            if (row.wireRunId() != null) {
                stretchesOf.computeIfAbsent(row.wireRunId() + ":" + row.activityId(), key -> new Stretches()).add(row);
                BigDecimal[] metres = metresOf.computeIfAbsent(row.wireRunId() + ":" + row.activityId(),
                        key -> new BigDecimal[]{BigDecimal.ZERO, BigDecimal.ZERO});
                int slot = ReportRules.DRAFT.equals(row.reportStatus()) ? 1 : 0;
                metres[slot] = metres[slot].add(row.quantity());
            }
        }
        List<WireRun> shown = new ArrayList<>();
        List<BigDecimal[]> extents = new ArrayList<>();
        List<List<TrackMapResponse.WireActivity>> activitiesOfRun = new ArrayList<>();
        List<Weighted> ratios = new ArrayList<>();
        for (WireRun run : wireRunRepository.findByTrackIdOrderByStartKpAscIdAsc(trackId)) {
            List<TrackMapResponse.WireActivity> activities = new ArrayList<>();
            List<Coverage> coverages = new ArrayList<>();
            Weighted ratio = new Weighted();
            boolean anything = false;
            for (WorkActivity activity : wiring) {
                // Solo lo que le aplica a su sistema: un tramo de rigida no lleva sustentador ni pendolas.
                if (!activity.appliesTo(run.getSystem())) {
                    continue;
                }
                BigDecimal[] metres = metresOf.getOrDefault(run.getId() + ":" + activity.getId(), NO_METRES);
                BigDecimal done = metres[0];
                BigDecimal draft = metres[1];
                BigDecimal fraction = PlannedProgress.fraction(done, run.getLengthM());
                anything = anything || done.signum() > 0 || draft.signum() > 0;
                ratio.add(activity.getWeight(), fraction);
                coverages.add(Coverage.of(run, stretchesOf.getOrDefault(run.getId() + ":" + activity.getId(), Stretches.NONE),
                        run.getLengthM() != null && done.compareTo(run.getLengthM()) >= 0));
                activities.add(new TrackMapResponse.WireActivity(activity.getCode(), activity.getName(), done, draft, fraction,
                        TrackMapLayout.state(run.getLengthM() != null && done.compareTo(run.getLengthM()) >= 0,
                                done.signum() > 0 || draft.signum() > 0)));
            }
            if (!Boolean.TRUE.equals(run.getEnabled()) && !anything) {
                continue;
            }
            shown.add(run);
            runsById.put(run.getId(), run);
            coverageOf.put(run.getId(), coverages);
            extents.add(new BigDecimal[]{TrackMapLayout.position(poleKps, run.getStartKp()), TrackMapLayout.position(poleKps, run.getEndKp())});
            activitiesOfRun.add(activities);
            ratios.add(ratio);
        }
        List<Integer> lanes = TrackMapLayout.lanes(extents);
        List<TrackMapResponse.WireRun> runs = new ArrayList<>();
        for (int index = 0; index < shown.size(); index++) {
            WireRun run = shown.get(index);
            List<TrackMapResponse.WireActivity> activities = activitiesOfRun.get(index);
            runs.add(new TrackMapResponse.WireRun(run.getId(), run.getCode(), run.getStartKp(), run.getEndKp(), run.getLengthM(),
                    extents.get(index)[0], extents.get(index)[1], lanes.get(index), Boolean.TRUE.equals(run.getEnabled()),
                    ratios.get(index).value(),
                    TrackMapLayout.worst(activities.stream().map(TrackMapResponse.WireActivity::state).toList()), activities,
                    segments(coverageOf.get(run.getId()), poleKps), run.getSystem()));
        }
        return runs;
    }

    /**
     * Por donde va lo tendido de un canton: se corta donde empieza o acaba el tramo de alguna actividad, y cada
     * trozo esta hecho si todas lo tienen contado y empezado si alguna tiene algo, cuente o no. Dos trozos seguidos
     * que estan igual son uno.
     */
    private static List<TrackMapResponse.Segment> segments(List<Coverage> coverages, List<BigDecimal> poleKps) {
        java.util.TreeSet<BigDecimal> cuts = new java.util.TreeSet<>();
        for (Coverage coverage : coverages) {
            for (TrackMapLayout.Stretch stretch : coverage.any) {
                cuts.add(stretch.low());
                cuts.add(stretch.high());
            }
            for (TrackMapLayout.Stretch stretch : coverage.counted) {
                cuts.add(stretch.low());
                cuts.add(stretch.high());
            }
        }
        List<TrackMapResponse.Segment> segments = new ArrayList<>();
        BigDecimal low = null;
        for (BigDecimal high : cuts) {
            if (low != null) {
                BigDecimal from = low;
                boolean complete = coverages.stream().allMatch(coverage -> coverage.covers(from, high));
                boolean started = coverages.stream().anyMatch(coverage -> coverage.touches(from, high));
                if (started) {
                    boolean assumed = coverages.stream().anyMatch(coverage -> coverage.assumes(from, high));
                    State state = TrackMapLayout.state(complete, true);
                    TrackMapResponse.Segment last = segments.isEmpty() ? null : segments.getLast();
                    if (last != null && last.toKp().compareTo(from) == 0 && last.state() == state && last.assumed() == assumed) {
                        segments.set(segments.size() - 1, segment(last.fromKp(), high, state, assumed, poleKps));
                    } else {
                        segments.add(segment(from, high, state, assumed, poleKps));
                    }
                }
            }
            low = high;
        }
        return segments;
    }

    private static TrackMapResponse.Segment segment(BigDecimal low, BigDecimal high, State state, boolean assumed, List<BigDecimal> poleKps) {
        return new TrackMapResponse.Segment(low, high, TrackMapLayout.position(poleKps, low), TrackMapLayout.position(poleKps, high),
                state, assumed);
    }

    /**
     * Un vano por cada par de postes seguidos, con el tendido de los cantones activos que cubren su mitad: tendido
     * si lo que cada actividad lleva contado lo cubre entero, empezado si algo lo pisa, pendiente si no. Por donde
     * va lo tendido lo dice {@link Coverage}: los tramos dichos donde dicen, y lo que no dice donde, desde el inicio
     * del canton.
     */
    private static List<TrackMapResponse.Span> spans(List<WorkElement> poles, List<TrackMapResponse.WireRun> wireRuns,
                                                     Map<UUID, List<Coverage>> coverageOf, Map<UUID, WireRun> runsById) {
        List<TrackMapResponse.Span> spans = new ArrayList<>();
        for (int index = 0; index + 1 < poles.size(); index++) {
            BigDecimal middle = BigDecimal.valueOf(index).add(TrackMapLayout.OVERHANG);
            List<TrackMapResponse.WireRun> covering = wireRuns.stream()
                    // Solo la catenaria dibuja el vano: un feeder o un retorno que pasa por el es otro cable.
                    .filter(run -> run.enabled() && run.system() != null && run.system().isCatenary()
                            && run.state() != null && run.startPosition() != null && run.endPosition() != null
                            && run.startPosition().min(run.endPosition()).compareTo(middle) <= 0
                            && run.startPosition().max(run.endPosition()).compareTo(middle) >= 0)
                    .toList();
            BigDecimal from = poles.get(index).getKp();
            BigDecimal to = poles.get(index + 1).getKp();
            List<State> states = new ArrayList<>();
            for (TrackMapResponse.WireRun run : covering) {
                states.add(stateOnSpan(run, runsById.get(run.id()), coverageOf.getOrDefault(run.id(), List.of()), from, to));
            }
            spans.add(new TrackMapResponse.Span(index, from == null || to == null ? null : to.subtract(from).abs(),
                    TrackMapLayout.worst(states), covering.stream().map(TrackMapResponse.WireRun::code).toList(),
                    covering.isEmpty() ? null : covering.getFirst().system()));
        }
        return spans;
    }

    /** Como esta el tendido de un canton en un vano: el peor de sus actividades, cada una con lo que lleva ahi. */
    private static State stateOnSpan(TrackMapResponse.WireRun run, WireRun entity, List<Coverage> coverages, BigDecimal from, BigDecimal to) {
        if (from == null || to == null || from.compareTo(to) == 0 || entity == null) {
            return run.state();
        }
        // La parte del vano que es de este canton: uno que acaba a medio vano solo responde de su trozo.
        BigDecimal low = from.min(to).max(entity.getStartKp().min(entity.getEndKp()));
        BigDecimal high = from.max(to).min(entity.getStartKp().max(entity.getEndKp()));
        if (low.compareTo(high) >= 0) {
            return run.state();
        }
        List<State> states = coverages.stream()
                .map(coverage -> TrackMapLayout.state(coverage.covers(low, high), coverage.touches(low, high)))
                .toList();
        return states.isEmpty() ? run.state() : TrackMapLayout.worst(states);
    }

    /**
     * Por donde lleva tendido una actividad un canton: lo que cuenta ({@code counted}) y lo que hay, cuente o este
     * en un borrador ({@code any}). Una actividad con todos sus metros es el canton entero.
     */
    private static final class Coverage {
        final List<TrackMapLayout.Stretch> counted;
        final List<TrackMapLayout.Stretch> any;

        private Coverage(List<TrackMapLayout.Stretch> counted, List<TrackMapLayout.Stretch> any) {
            this.counted = counted;
            this.any = any;
        }

        static Coverage of(WireRun run, Stretches stretches, boolean complete) {
            BigDecimal start = run.getStartKp();
            BigDecimal end = run.getEndKp();
            if (complete) {
                List<TrackMapLayout.Stretch> whole = List.of(new TrackMapLayout.Stretch(start.min(end), start.max(end), false));
                return new Coverage(whole, whole);
            }
            // Los metros sin situar, en unidades de kp: un canton con su longitud dicha a mano no mide lo que sus kp.
            BigDecimal span = end.subtract(start).abs();
            BigDecimal factor = run.getLengthM() == null || run.getLengthM().signum() <= 0
                    ? BigDecimal.ONE : span.divide(run.getLengthM(), 9, RoundingMode.HALF_UP);
            List<BigDecimal[]> all = new ArrayList<>(stretches.counted);
            all.addAll(stretches.draft);
            return new Coverage(
                    TrackMapLayout.coverage(stretches.counted, scaled(stretches.unlocatedCounted, factor), start, end),
                    TrackMapLayout.coverage(all, scaled(stretches.unlocatedCounted.add(stretches.unlocatedDraft), factor), start, end));
        }

        private static BigDecimal scaled(BigDecimal metres, BigDecimal factor) {
            return metres.multiply(factor).setScale(3, RoundingMode.HALF_UP);
        }

        boolean covers(BigDecimal low, BigDecimal high) {
            return TrackMapLayout.covers(pairs(counted), low, high);
        }

        boolean touches(BigDecimal low, BigDecimal high) {
            return TrackMapLayout.overlaps(pairs(any), low, high);
        }

        boolean assumes(BigDecimal low, BigDecimal high) {
            return TrackMapLayout.overlaps(pairs(any.stream().filter(TrackMapLayout.Stretch::assumed).toList()), low, high);
        }

        private static List<BigDecimal[]> pairs(List<TrackMapLayout.Stretch> stretches) {
            return stretches.stream().map(stretch -> new BigDecimal[]{stretch.low(), stretch.high()}).toList();
        }
    }

    /** Lo registrado de una actividad sobre un canton: los tramos dichos, y los metros que no dicen donde. */
    private static final class Stretches {
        static final Stretches NONE = new Stretches();

        final List<BigDecimal[]> counted = new ArrayList<>();
        final List<BigDecimal[]> draft = new ArrayList<>();
        BigDecimal unlocatedCounted = BigDecimal.ZERO;
        BigDecimal unlocatedDraft = BigDecimal.ZERO;

        void add(RecordedRow row) {
            boolean isDraft = ReportRules.DRAFT.equals(row.reportStatus());
            if (row.fromKp() == null || row.toKp() == null) {
                if (isDraft) {
                    unlocatedDraft = unlocatedDraft.add(row.quantity());
                } else {
                    unlocatedCounted = unlocatedCounted.add(row.quantity());
                }
                return;
            }
            (isDraft ? draft : counted).add(new BigDecimal[]{row.fromKp(), row.toKp()});
        }
    }

    /** El avance de cada fase con algo que hacer en la via, ponderando sus actividades como el total. */
    private static List<TrackMapResponse.Stage> stages(List<ProgressRow> rows, List<WorkActivity> catalogue) {
        List<TrackMapResponse.Stage> stages = new ArrayList<>();
        for (WorkStage stage : WorkStage.values()) {
            BigDecimal ratio = ratio(rows, catalogue, stage);
            if (ratio == null) {
                continue;
            }
            // Hecha es hecha del todo, no un 99,996 % redondeado: se mira lo que queda, no la fraccion.
            boolean complete = catalogue.stream().filter(activity -> activity.getStage() == stage)
                    .allMatch(activity -> sum(rows, activity, ProgressRow::done).compareTo(sum(rows, activity, ProgressRow::total)) >= 0);
            boolean started = catalogue.stream().filter(activity -> activity.getStage() == stage)
                    .anyMatch(activity -> sum(rows, activity, ProgressRow::done).signum() > 0);
            stages.add(new TrackMapResponse.Stage(stage, ratio, TrackMapLayout.state(complete, started)));
        }
        return stages;
    }

    /** {@code suma(peso x hecho/total) / suma(peso)} de las actividades con algo que hacer; de una fase, o de todas. */
    private static BigDecimal ratio(List<ProgressRow> rows, List<WorkActivity> catalogue, WorkStage stage) {
        Weighted ratio = new Weighted();
        for (WorkActivity activity : catalogue) {
            if (stage != null && activity.getStage() != stage) {
                continue;
            }
            BigDecimal total = sum(rows, activity, ProgressRow::total);
            if (total.signum() > 0) {
                ratio.add(activity.getWeight(), PlannedProgress.fraction(sum(rows, activity, ProgressRow::done), total));
            }
        }
        return ratio.value();
    }

    private static BigDecimal sum(List<ProgressRow> rows, WorkActivity activity, Function<ProgressRow, BigDecimal> value) {
        return rows.stream().filter(row -> row.activityId().equals(activity.getId())).map(value).filter(Objects::nonNull)
                .reduce(BigDecimal.ZERO, BigDecimal::add);
    }

    /** Lo que le aplica a algo, lo que cuenta y lo que esta en un borrador, con los nombres de lo que falta. */
    private static final class Tally {
        private int total;
        private int done;
        private int draft;
        private final Set<String> pending = new LinkedHashSet<>();

        /** @param counts nulo si no hay nada registrado; si lo hay, si cuenta ya o esta en un borrador */
        void add(String activityName, Boolean counts) {
            total++;
            if (Boolean.TRUE.equals(counts)) {
                done++;
                return;
            }
            if (counts != null) {
                draft++;
            }
            pending.add(activityName);
        }

        boolean started() {
            return done > 0 || draft > 0;
        }

        TrackMapResponse.Part part() {
            return new TrackMapResponse.Part(TrackMapLayout.state(done == total, started()), total, done, draft, List.copyOf(pending));
        }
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
