package com.alejandro.mtoproduction.domain.model;

import com.alejandro.mtoproduction.domain.model.WireRunPlanner.AnchorPoint;
import com.alejandro.mtoproduction.domain.model.WireRunPlanner.PlannedRun;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

/** Las reglas sin framework. */
class DomainModelTest {

    @Test
    void thereIsAWireRunBetweenEveryTwoConsecutiveAnchorages() {
        List<PlannedRun> runs = WireRunPlanner.plan(List.of(anchor("68-1.00", "68100"), anchor("69-3.25", "69325"), anchor("70-5.10", "70510")));

        assertEquals(2, runs.size());
        assertEquals("C-01", runs.get(0).code());
        assertEquals(0, new BigDecimal("1225").compareTo(runs.get(0).lengthM()));
        assertEquals("68-1.00", runs.get(0).startProfile());
        assertEquals("69-3.25", runs.get(0).endProfile());
        assertEquals("C-02", runs.get(1).code());
        assertEquals(0, new BigDecimal("69325").compareTo(runs.get(1).startKp()));
    }

    /**
     * El patron real de una via general (EP4, TRACK 1): los anclajes vienen de dos en dos, a unos 150 m, porque
     * dos cantones consecutivos se solapan. El canton va del primero de una pareja al segundo de la siguiente.
     */
    @Test
    void consecutiveWireRunsOverlapSoARunGoesFromTheFirstAnchorOfAPairToTheSecondOfTheNext() {
        List<PlannedRun> runs = WireRunPlanner.plan(List.of(anchor("31-1.13", "31700.65"), anchor("31-1.16", "31850.65"),
                anchor("32-1.12", "32514.65"), anchor("32-1.15", "32662.65"), anchor("33-1.13", "33662.15"), anchor("33-1.15", "33780.75")));

        assertEquals(List.of("31-1.13 > 32-1.15", "32-1.12 > 33-1.15"), runs.stream().map(run -> run.startProfile() + " > " + run.endProfile()).toList());
        assertEquals(0, new BigDecimal("962").compareTo(runs.get(0).lengthM()));
        assertEquals(0, new BigDecimal("1266.1").compareTo(runs.get(1).lengthM()));
        assertNull(runs.get(0).warning());
    }

    /** Un canton de mas de 1.400 m se propone igual, con su aviso; y varios anclajes a menos de un solape son un solo canton. */
    @Test
    void aRunOverTheDesignMaximumIsProposedWithAWarningAndAShortTrackIsOneRun() {
        PlannedRun tooLong = WireRunPlanner.plan(List.of(anchor("A", "0"), anchor("B", "1500"))).getFirst();
        assertTrue(tooLong.warning().contains("1.400 m"));

        List<PlannedRun> siding = WireRunPlanner.plan(List.of(anchor("A", "100"), anchor("B", "180"), anchor("C", "350")));
        assertEquals(1, siding.size());
        assertEquals("A", siding.getFirst().startProfile());
        assertEquals("C", siding.getFirst().endProfile());
    }

    /** Delimitan un canton los anclajes de sustentador e hilo de contacto; los de feeder, los de retorno y los seccionamientos, no. */
    @Test
    void onlyTheAnchoragesOfTheCatenaryDelimitAWireRun() {
        for (String code : List.of("CP+AnMC", "FP+AnMC", "CP/TX-P/1100", "CP/Tunnel", "FP/Tunnel", "An1CW", "An2CW", "IO,CP+AnMC", "fp+anmc|AnRW")) {
            assertTrue(WireRunPlanner.isCatenaryTermination(code), code);
        }
        for (String code : List.of("IO", "AnRW", "AnRW2", "AnFW", "AnRW/Tunnel", "IO,AnRW", "")) {
            assertTrue(!WireRunPlanner.isCatenaryTermination(code), code);
        }
        assertTrue(!WireRunPlanner.isCatenaryTermination(null));
    }

    /** Una via que se recorre al reves del kp: el canton sigue yendo del kp menor al mayor. */
    @Test
    void aWireRunGoesFromTheLowerKpToTheHigherWhateverTheOrderOfTheTrack() {
        PlannedRun run = WireRunPlanner.plan(List.of(anchor("B", "500"), anchor("A", "-120.5"))).getFirst();

        assertEquals(0, new BigDecimal("-120.5").compareTo(run.startKp()));
        assertEquals(0, new BigDecimal("500").compareTo(run.endKp()));
        assertEquals(0, new BigDecimal("620.5").compareTo(run.lengthM()));
        assertEquals("A", run.startProfile());
    }

    @Test
    void anAnchorageWithoutKpOrTwoAtTheSameKpGiveNoWireRun() {
        assertTrue(WireRunPlanner.plan(List.of(anchor("A", "100"))).isEmpty(), "One anchorage alone");
        assertTrue(WireRunPlanner.plan(List.of(anchor("A", "100"), new AnchorPoint("B", null))).isEmpty(), "Without kp it does not count");
        assertTrue(WireRunPlanner.plan(List.of(anchor("A", "100"), anchor("B", "100.000"))).isEmpty(), "Two on the same portal");
        assertEquals(1, WireRunPlanner.plan(List.of(anchor("A", "100"), new AnchorPoint("X", null), anchor("B", "300"))).size());
    }

    @Test
    void aReportGoesFromDraftToSubmittedToApprovedAndOnlyADraftIsEdited() {
        assertTrue(ReportRules.editViolation("DRAFT").isEmpty());
        assertTrue(ReportRules.editViolation("SUBMITTED").isPresent());
        assertTrue(ReportRules.editViolation("APPROVED").isPresent());

        assertTrue(ReportRules.submitViolation("DRAFT", 3, null).isEmpty());
        assertTrue(ReportRules.submitViolation("DRAFT", 0, "Lluvia").isEmpty(), "A lost day is a report too");
        assertTrue(ReportRules.submitViolation("DRAFT", 0, " ").isPresent(), "Nothing done and no reason");
        assertTrue(ReportRules.submitViolation("SUBMITTED", 3, null).isPresent());

        assertTrue(ReportRules.approveViolation("SUBMITTED").isEmpty());
        assertTrue(ReportRules.approveViolation("DRAFT").isPresent());
        assertTrue(ReportRules.rejectViolation("SUBMITTED").isEmpty());
        assertTrue(ReportRules.rejectViolation("APPROVED").isPresent(), "An approved report does not go back");
    }

    @Test
    void whatWasPlannedIsLinearBetweenTheStartAndTheEnd() {
        LocalDate start = LocalDate.parse("2026-12-01");
        LocalDate end = LocalDate.parse("2026-12-10");

        assertEquals(0, BigDecimal.ZERO.compareTo(PlannedProgress.ratio(start, end, LocalDate.parse("2026-11-30"))));
        assertEquals(0, new BigDecimal("0.1").compareTo(PlannedProgress.ratio(start, end, start)), "The first of ten days");
        assertEquals(0, new BigDecimal("0.5").compareTo(PlannedProgress.ratio(start, end, LocalDate.parse("2026-12-05"))));
        assertEquals(0, BigDecimal.ONE.compareTo(PlannedProgress.ratio(start, end, end)));
        assertEquals(0, BigDecimal.ONE.compareTo(PlannedProgress.ratio(start, end, LocalDate.parse("2027-01-01"))));
        assertEquals(0, BigDecimal.ONE.compareTo(PlannedProgress.ratio(start, start, start)), "A one-day activity");
    }

    @Test
    void anActivityIsAheadOnTrackOrBehindWithinATolerance() {
        assertEquals(PlannedProgress.Status.AHEAD, PlannedProgress.status(new BigDecimal("0.60"), new BigDecimal("0.50")));
        assertEquals(PlannedProgress.Status.BEHIND, PlannedProgress.status(new BigDecimal("0.40"), new BigDecimal("0.50")));
        assertEquals(PlannedProgress.Status.ON_TRACK, PlannedProgress.status(new BigDecimal("0.51"), new BigDecimal("0.50")));
        assertEquals(PlannedProgress.Status.ON_TRACK, PlannedProgress.status(new BigDecimal("0.48"), new BigDecimal("0.50")), "On the edge");
        assertNull(PlannedProgress.status(new BigDecimal("0.5"), null), "Nothing planned to compare with");

        assertNull(PlannedProgress.fraction(BigDecimal.ZERO, BigDecimal.ZERO), "Nothing to do");
        assertEquals(0, new BigDecimal("0.3333").compareTo(PlannedProgress.fraction(BigDecimal.ONE, new BigDecimal("3"))));
        assertEquals(0, BigDecimal.ONE.compareTo(PlannedProgress.fraction(new BigDecimal("5"), new BigDecimal("4"))), "Never over the whole");
    }

    @Test
    void aWeightedAverageLeavesOutWhatHasNoWeightOrNoValue() {
        WeightedAverage average = new WeightedAverage();
        assertNull(average.value(), "Nothing to average");
        average.add(new BigDecimal("3"), new BigDecimal("0.5"));
        average.add(new BigDecimal("1"), BigDecimal.ONE);
        average.add(new BigDecimal("9"), null);
        average.add(BigDecimal.ZERO, BigDecimal.ONE);
        assertEquals(new BigDecimal("0.6250"), average.value());
    }

    /** El ritmo es una regla de tres de los ultimos dias; sin avance no hay fecha, y una absurda tampoco se dice. */
    @Test
    void thePaceIsWhatWasGainedTurnedIntoAMonthAndWhereItLeads() {
        LocalDate today = LocalDate.parse("2026-12-31");

        WorkPace pace = WorkPace.of(new BigDecimal("0.20"), new BigDecimal("0.38"), today, 90).orElseThrow();
        assertEquals(0, new BigDecimal("0.06").compareTo(pace.ratioPerMonth()));
        assertEquals(today.plusDays(310), pace.expectedEnd(), "0.62 left at 0.002 a day");

        WorkPace stopped = WorkPace.of(new BigDecimal("0.38"), new BigDecimal("0.38"), today, 90).orElseThrow();
        assertEquals(0, stopped.ratioPerMonth().signum());
        assertNull(stopped.expectedEnd(), "At no pace it never ends");
        assertNull(WorkPace.of(new BigDecimal("0.9"), BigDecimal.ONE, today, 90).orElseThrow().expectedEnd(), "Already finished");
        assertNull(WorkPace.of(BigDecimal.ZERO, new BigDecimal("0.0001"), today, 90).orElseThrow().expectedEnd(), "Centuries away");
        assertTrue(WorkPace.of(BigDecimal.ZERO, BigDecimal.ONE, today, 0).isEmpty(), "No days, no pace");
        assertTrue(WorkPace.of(null, null, today, 90).isEmpty(), "Nothing to do");
    }

    @Test
    void thePeriodSaysItsMonthsAndTheDaysWhereTheCurveIsLookedAt() {
        WorkPeriod period = new WorkPeriod(LocalDate.parse("2026-10-15"), LocalDate.parse("2027-01-31"));
        LocalDate today = LocalDate.parse("2026-12-20");

        assertTrue(period.violation().isEmpty());
        assertEquals(today, period.asOf(today));
        assertEquals(List.of("2026-10", "2026-11", "2026-12"), period.monthsUntil(today).stream().map(Object::toString).toList());
        assertEquals(List.of("2026-10-14", "2026-10-31", "2026-11-30", "2026-12-20", "2026-12-31", "2027-01-31"),
                period.milestones(today).stream().map(Object::toString).toList(), "The eve, each month end, today and the last day, once");

        assertEquals(LocalDate.parse("2027-01-31"), period.asOf(LocalDate.parse("2028-01-01")), "A period that is over");
        assertTrue(period.monthsUntil(LocalDate.parse("2026-09-30")).isEmpty(), "One that has not started");
        assertTrue(new WorkPeriod(today, today.minusDays(1)).violation().isPresent());
        assertTrue(new WorkPeriod(today, today.plusYears(11)).violation().isPresent());
        assertEquals(today.plusYears(WorkPeriod.MAX_YEARS), WorkPeriod.ofTheWorks(today, LocalDate.parse("2206-01-01")).to(), "A mistyped year does not stretch it");
    }

    @Test
    void theSituationOfAnActivitySaysItInOneWord() {
        BigDecimal total = new BigDecimal("40000");
        BigDecimal half = new BigDecimal("0.5");
        assertEquals(ActivitySituation.FINISHED, ActivitySituation.of(total, total, half));
        assertEquals(ActivitySituation.ON_TRACK, ActivitySituation.of(total, new BigDecimal("39999"), BigDecimal.ONE), "One metre short is not finished");
        assertEquals(ActivitySituation.AHEAD, ActivitySituation.of(total, new BigDecimal("30000"), half));
        assertEquals(ActivitySituation.BEHIND, ActivitySituation.of(total, BigDecimal.ZERO, half));
        assertEquals(ActivitySituation.NOT_DUE, ActivitySituation.of(total, BigDecimal.ZERO, new BigDecimal("0.0000")));
        assertEquals(ActivitySituation.UNPLANNED, ActivitySituation.of(total, BigDecimal.ZERO, null));
    }

    @Test
    void aKpFallsOnTheAxisOfThePolesBetweenItsTwoNeighbours() {
        List<BigDecimal> poles = Arrays.asList(new BigDecimal("100"), new BigDecimal("150"), null, new BigDecimal("250"));

        assertEquals(0, BigDecimal.ONE.compareTo(TrackMapLayout.position(poles, new BigDecimal("150.000"))), "On a pole");
        assertEquals(0, new BigDecimal("0.5").compareTo(TrackMapLayout.position(poles, new BigDecimal("125"))));
        assertEquals(0, new BigDecimal("2").compareTo(TrackMapLayout.position(poles, new BigDecimal("200"))),
                "A pole without kp delimits nothing: half way between the second and the fourth");
        assertEquals(0, new BigDecimal("-0.5").compareTo(TrackMapLayout.position(poles, new BigDecimal("20"))), "Before the first: half a span out");
        assertEquals(0, new BigDecimal("3.5").compareTo(TrackMapLayout.position(poles, new BigDecimal("900"))));
        assertNull(TrackMapLayout.position(poles, null));
        assertNull(TrackMapLayout.position(List.of(), BigDecimal.TEN), "Without poles there is no axis");
        // Con un solo poste, o todos en el mismo kp, lo de despues va detras y lo de antes, delante.
        assertEquals(0, new BigDecimal("0.5").compareTo(TrackMapLayout.position(List.of(new BigDecimal("100")), new BigDecimal("150"))));
        assertEquals(0, new BigDecimal("-0.5").compareTo(TrackMapLayout.position(List.of(new BigDecimal("100")), new BigDecimal("50"))));
        assertEquals(0, new BigDecimal("1.5").compareTo(
                TrackMapLayout.position(List.of(new BigDecimal("100"), new BigDecimal("100")), new BigDecimal("150"))));
        // Hacia atras, lo de mas kp queda antes del primero.
        List<BigDecimal> backwards = List.of(new BigDecimal("300"), new BigDecimal("200"));
        assertEquals(0, new BigDecimal("-0.5").compareTo(TrackMapLayout.position(backwards, new BigDecimal("350"))));
        assertEquals(0, new BigDecimal("1.5").compareTo(TrackMapLayout.position(backwards, new BigDecimal("120"))));
        // Una via kilometrada hacia atras se lee igual.
        assertEquals(0, new BigDecimal("0.2").compareTo(
                TrackMapLayout.position(List.of(new BigDecimal("300"), new BigDecimal("200")), new BigDecimal("280"))));
    }

    @Test
    void wireRunsThatOverlapGoInDifferentLanesAndAStateIsTheWorstOfItsParts() {
        List<Integer> lanes = TrackMapLayout.lanes(List.of(span("0", "2"), span("1.8", "4"), span("4", "6"), span("5", "7"),
                new BigDecimal[]{null, null}));

        assertEquals(List.of(0, 1, 0, 1, 0), lanes, "The third only touches the end of the first; the fourth overlaps the third");

        // En una via kilometrada hacia atras llegan por su kp, de derecha a izquierda: tres que solo se tocan, un carril.
        assertEquals(List.of(0, 0, 0), TrackMapLayout.lanes(List.of(span("3", "2"), span("2", "1"), span("1", "0"))));
        assertEquals(List.of(1, 0), TrackMapLayout.lanes(List.of(span("2", "5"), span("0", "3"))), "In the order they came");

        assertEquals(TrackMapLayout.State.DONE, TrackMapLayout.state(true, true));
        assertEquals(TrackMapLayout.State.IN_PROGRESS, TrackMapLayout.state(false, true));
        assertEquals(TrackMapLayout.State.PENDING, TrackMapLayout.state(false, false));
        assertEquals(TrackMapLayout.State.DONE, TrackMapLayout.worst(List.of(TrackMapLayout.State.DONE, TrackMapLayout.State.DONE)));
        assertEquals(TrackMapLayout.State.PENDING, TrackMapLayout.worst(List.of(TrackMapLayout.State.PENDING)));
        assertEquals(TrackMapLayout.State.IN_PROGRESS, TrackMapLayout.worst(List.of(TrackMapLayout.State.DONE, TrackMapLayout.State.PENDING)));
        assertNull(TrackMapLayout.worst(List.of()), "Nothing to judge");
    }

    @Test
    void stretchesOfKpCoverASpanOnlyIfTogetherTheyLeaveNoGap() {
        BigDecimal low = new BigDecimal("100");
        BigDecimal high = new BigDecimal("150");

        assertTrue(TrackMapLayout.covers(List.<BigDecimal[]>of(span("90", "160")), low, high));
        assertTrue(TrackMapLayout.covers(List.of(span("130", "150"), span("125", "100"), span("125", "130")), low, high),
                "In any order and in either direction, as long as they touch");
        assertEquals(false, TrackMapLayout.covers(List.of(span("100", "120"), span("121", "150")), low, high), "A metre missing");
        assertEquals(false, TrackMapLayout.covers(List.of(), low, high));
        assertTrue(TrackMapLayout.overlaps(List.<BigDecimal[]>of(span("140", "400")), low, high));
        assertEquals(false, TrackMapLayout.overlaps(List.of(span("150", "400"), span("0", "100")), low, high), "Touching an end is not being in it");
    }

    private static BigDecimal[] span(String from, String to) {
        return new BigDecimal[]{new BigDecimal(from), new BigDecimal(to)};
    }

    /**
     * Una via de metro como la Linha Rubi: rigida de solape a solape hasta la transicion, despues postes con sus
     * anclajes de hilo de contacto de dos en dos, y otra vez rigida.
     */
    @Test
    void aMetroTrackIsPlannedByStretchesOfRigidAndOfPoles() {
        List<PlannedRun> runs = WireRunPlanner.planTrack(List.of(
                support("R1", "-2.84", true, false, false), support("R2", "197.86", true, false, true),
                // Sin tipo de soporte, en medio de la rigida: es del sistema del anterior y no la parte.
                support("R?", "300", null, false, false),
                support("R3", "384.06", true, false, true), support("R4", "1110", true, false, false),
                support("P1", "1120.2", false, false, false),
                support("P2", "1433.56", false, true, false), support("P3", "1453.56", false, true, false),
                support("P4", "1513.56", false, true, false), support("P5", "1533.56", false, true, false),
                support("P6", "2000", false, true, false), support("P7", "2020", false, true, false),
                support("P8", "4070.5", false, false, false),
                support("R5", "4080.9", true, false, false), support("R6", "4174.9", true, false, true),
                support("R7", "4563.41", true, false, false),
                support("X", null, true, false, true)));

        assertEquals(List.of(
                "C-01 R1>R2 rigid", "C-02 R2>R3 rigid", "C-03 R3>R4 rigid",
                // De la transicion al segundo anclaje del primer solape; entre solapes, como siempre; y hasta la otra transicion.
                "C-04 P1>P3 poles", "C-05 P4>P7 poles", "C-06 P6>P8 poles",
                "C-07 R5>R6 rigid", "C-08 R6>R7 rigid"),
                runs.stream().map(run -> run.code() + " " + run.startProfile() + ">" + run.endProfile() + (run.rigid() ? " rigid" : " poles")).toList());
        assertEquals(0, new BigDecimal("200.70").compareTo(runs.getFirst().lengthM()));
        assertNull(runs.get(2).warning(), "A rigid run is not tensioned: no maximum length");
        assertEquals(WireRunPlanner.TOO_LONG, runs.get(5).warning(), "A tensioned one is, also next to a rigid stretch");

        // Un tramo con poste sin anclajes, entre dos de rigida: uno de punta a punta.
        List<PlannedRun> bare = WireRunPlanner.planTrack(List.of(support("R1", "0", true, false, false), support("R2", "100", true, false, false),
                support("P1", "110", false, false, false), support("P2", "300", false, false, false), support("R3", "310", true, false, false)));
        assertEquals(List.of("R1>R2", "P1>P2"), bare.stream().map(run -> run.startProfile() + ">" + run.endProfile()).toList(),
                "And a rigid support alone gives no run");

        // Sin ningun soporte de rigida, lo de siempre: solo entre anclajes.
        List<PlannedRun> railway = WireRunPlanner.planTrack(List.of(support("A", "0", false, true, false), support("B", "500", null, false, true),
                support("C", "1000", false, true, false)));
        assertEquals(WireRunPlanner.plan(List.of(anchor("A", "0"), anchor("C", "1000"))), railway);
        assertTrue(WireRunPlanner.planTrack(List.of()).isEmpty());

        assertTrue(WireRunPlanner.isOverlap("S/A, OVERLAP"));
        assertTrue(WireRunPlanner.isOverlap("a|overlap"));
        assertTrue(!WireRunPlanner.isOverlap("S/A") && !WireRunPlanner.isOverlap(null));
    }

    private static WireRunPlanner.Support support(String code, String kp, Boolean rigid, boolean anchor, boolean overlap) {
        return new WireRunPlanner.Support(code, kp == null ? null : new BigDecimal(kp), rigid, anchor, overlap);
    }

    private static AnchorPoint anchor(String code, String kp) {
        return new AnchorPoint(code, new BigDecimal(kp));
    }

    @Test
    void whatIsStrungWithoutSayingWhereFillsTheWireRunFromItsStart() {
        BigDecimal start = new BigDecimal("100");
        BigDecimal end = new BigDecimal("400");
        // Sin nada dicho: desde el inicio.
        List<TrackMapLayout.Stretch> plain = TrackMapLayout.coverage(List.of(), new BigDecimal("120"), start, end);
        assertEquals(1, plain.size());
        assertEquals(0, new BigDecimal("100").compareTo(plain.getFirst().low()));
        assertEquals(0, new BigDecimal("220").compareTo(plain.getFirst().high()));
        assertTrue(plain.getFirst().assumed());

        // Con un tramo dicho en medio: lo supuesto llena lo libre de antes y sigue detras de el.
        List<TrackMapLayout.Stretch> mixed = TrackMapLayout.coverage(List.<BigDecimal[]>of(new BigDecimal[]{new BigDecimal("200"), new BigDecimal("150")},
                new BigDecimal[]{new BigDecimal("190"), new BigDecimal("250")}), new BigDecimal("80"), start, end);
        assertEquals(List.of("100-150:true", "150-250:false", "250-280:true"), mixed.stream()
                .map(stretch -> stretch.low().toBigInteger() + "-" + stretch.high().toBigInteger() + ":" + stretch.assumed()).toList());

        // Un canton kilometrado hacia atras empieza por su kp mas alto; lo que sobra no pasa de su final.
        List<TrackMapLayout.Stretch> backwards = TrackMapLayout.coverage(List.of(), new BigDecimal("50"), end, start);
        assertEquals(0, new BigDecimal("350").compareTo(backwards.getFirst().low()));
        assertEquals(0, new BigDecimal("400").compareTo(backwards.getFirst().high()));
        List<TrackMapLayout.Stretch> tooMuch = TrackMapLayout.coverage(List.of(), new BigDecimal("900"), start, end);
        assertEquals(0, new BigDecimal("400").compareTo(tooMuch.getFirst().high()));

        // Un tramo fuera del canton no cubre nada, y uno que sobresale se recorta.
        assertTrue(TrackMapLayout.coverage(List.<BigDecimal[]>of(new BigDecimal[]{new BigDecimal("10"), new BigDecimal("90")}), BigDecimal.ZERO,
                start, end).isEmpty());
        List<TrackMapLayout.Stretch> clipped = TrackMapLayout.coverage(List.<BigDecimal[]>of(new BigDecimal[]{new BigDecimal("350"), new BigDecimal("500")}),
                null, start, end);
        assertEquals(0, new BigDecimal("400").compareTo(clipped.getFirst().high()));
        assertFalse(clipped.getFirst().assumed());
    }

    /** Marcar a mano un canton rellena lo que falta, con su sitio si se sabe, y nunca pasa de su longitud. */
    @Test
    void markingAWireRunFillsOnlyWhatIsMissingOfIt() {
        WireRunFill.Run run = new WireRunFill.Run(new BigDecimal("1000"), new BigDecimal("2000"), new BigDecimal("1000"));
        assertEquals(List.of("1000@1000-2000"), fill(run, List.of(), null, null), "Nothing yet: the whole of it");

        // Con el centro ya hecho en un parte: lo de antes y lo de despues.
        List<WireRunFill.Recorded> middle = List.of(recorded("200", "1600", "1400"));
        assertEquals(List.of("400@1000-1400", "400@1600-2000"), fill(run, middle, null, null));
        // Entre dos KP, en el sentido que sea, solo lo que cae dentro y falta; y lo de fuera del canton no cuenta.
        assertEquals(List.of("100@1300-1400", "50@1600-1650"), fill(run, middle, "1650", "1300"));
        assertEquals(List.of("300@1700-2000"), fill(run, middle, "1700", "9000"));
        assertEquals(List.of(), fill(run, middle, "1450", "1550"), "Already done there");
        assertEquals(List.of(), fill(run, middle, "2000", "2500"), "It only touches its end");

        // Con metros que no dicen donde, lo que falta tampoco se sabe donde va.
        assertEquals(List.of("700@?"), fill(run, List.of(recorded("300", null, null)), null, null));
        assertEquals(List.of("50@1000-2000"), fill(run, List.of(recorded("950", null, null)), "1000", "2000").stream()
                .map(piece -> piece.replace("?", "1000-2000")).toList(), "Never more than what is left");
        assertEquals(List.of(), fill(run, List.of(recorded("1000", null, null)), null, null), "It is already whole");
    }

    /** La longitud del hilo no siempre es la distancia entre los KP: marcado por partes llega justo a ella. */
    @Test
    void aWireRunMarkedInPartsReachesExactlyItsLength() {
        WireRunFill.Run longer = new WireRunFill.Run(new BigDecimal("0"), new BigDecimal("900"), new BigDecimal("1000"));
        assertEquals(List.of("333.333@0-300"), fill(longer, List.of(), "0", "300"));
        List<WireRunFill.Recorded> first = List.of(recorded("333.333", "0", "300"));
        assertEquals(List.of("333.333@300-600"), fill(longer, first, "300", "600"));
        assertEquals(List.of("333.334@600-900"), fill(longer, List.of(first.getFirst(), recorded("333.333", "300", "600")), "600", "900"));
        // Los tramos ya lo cubren y le faltan metros: solo se completa marcando el canton entero.
        List<WireRunFill.Recorded> covered = List.of(recorded("900", "0", "900"));
        assertEquals(List.of("100@?"), fill(longer, covered, null, null));
        assertEquals(List.of(), fill(longer, covered, "100", "200"));

        // Kilometrado hacia atras, y uno que no mide nada entre sus KP.
        assertEquals(List.of("500@100-600"), fill(new WireRunFill.Run(new BigDecimal("600"), new BigDecimal("100"), new BigDecimal("500")),
                List.of(), null, null));
        WireRunFill.Run point = new WireRunFill.Run(new BigDecimal("50"), new BigDecimal("50"), new BigDecimal("80"));
        assertEquals(List.of("80@?"), fill(point, List.of(), null, null));
        assertEquals(List.of("80@?"), fill(point, List.of(), "0", "100"));
        assertEquals(List.of(), fill(point, List.of(), "60", "100"));
    }

    private static WireRunFill.Recorded recorded(String metres, String from, String to) {
        return new WireRunFill.Recorded(new BigDecimal(metres), from == null ? null : new BigDecimal(from), to == null ? null : new BigDecimal(to));
    }

    private static List<String> fill(WireRunFill.Run run, List<WireRunFill.Recorded> recorded, String from, String to) {
        return WireRunFill.missing(run, recorded, from == null ? null : new BigDecimal(from), to == null ? null : new BigDecimal(to)).stream()
                .map(piece -> plain(piece.metres()) + "@" + (piece.fromKp() == null ? "?" : plain(piece.fromKp()) + "-" + plain(piece.toKp())))
                .toList();
    }

    private static String plain(BigDecimal value) {
        return value.signum() == 0 ? "0" : value.stripTrailingZeros().toPlainString();
    }
}
