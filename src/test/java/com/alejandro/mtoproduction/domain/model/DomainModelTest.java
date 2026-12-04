package com.alejandro.mtoproduction.domain.model;

import com.alejandro.mtoproduction.domain.model.WireRunPlanner.AnchorPoint;
import com.alejandro.mtoproduction.domain.model.WireRunPlanner.PlannedRun;
import org.junit.jupiter.api.Test;

import java.math.BigDecimal;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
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

    private static AnchorPoint anchor(String code, String kp) {
        return new AnchorPoint(code, new BigDecimal(kp));
    }
}
