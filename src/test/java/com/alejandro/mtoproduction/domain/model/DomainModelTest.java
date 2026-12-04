package com.alejandro.mtoproduction.domain.model;

import com.alejandro.mtoproduction.domain.model.WireRunPlanner.AnchorPoint;
import com.alejandro.mtoproduction.domain.model.WireRunPlanner.PlannedRun;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    private static AnchorPoint anchor(String code, String kp) {
        return new AnchorPoint(code, new BigDecimal(kp));
    }
}
