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
}
