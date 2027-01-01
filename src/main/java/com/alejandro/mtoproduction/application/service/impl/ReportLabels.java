package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.export.ReportTone;
import com.alejandro.mtoproduction.domain.model.ActivitySituation;
import com.alejandro.mtoproduction.domain.model.PlannedProgress;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkStage;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;

import java.util.Locale;

/** Como se llama y de que color es cada cosa en los informes, que van en ingles. */
final class ReportLabels {

    private ReportLabels() {
    }

    /** El id de un paquete no tiene que ver con su nombre: sin el, se dice que es un id. */
    static String executionPackage(Long id, String name) {
        return name != null ? name : id == null ? "No package" : "Package #" + id;
    }

    static String track(Long id, String name) {
        return name != null ? name : id == null ? "No track" : "Track #" + id;
    }

    /** El catalogo esta en español y su codigo en ingles, y no cambia nunca: «POLE_ERECTION», «Pole erection». */
    static String activity(String code) {
        String words = code.toLowerCase(Locale.ROOT).replace('_', ' ');
        return Character.toUpperCase(words.charAt(0)) + words.substring(1);
    }

    static String of(WorkStage stage) {
        return switch (stage) {
            case FOUNDATION -> "Foundation";
            case POLE -> "Pole";
            case CANTILEVER -> "Cantilevers";
            case WIRING -> "Wiring";
            case EQUIPMENT -> "Equipment";
        };
    }

    static String of(WorkUnit unit) {
        return switch (unit) {
            case UNIT -> "units";
            case METRE -> "m";
        };
    }

    static String of(ActivitySituation situation) {
        return switch (situation) {
            case FINISHED -> "Finished";
            case AHEAD -> "Ahead";
            case ON_TRACK -> "On schedule";
            case BEHIND -> "Behind";
            case NOT_DUE -> "Not due yet";
            case UNPLANNED -> "Not planned";
        };
    }

    static ReportTone toneOf(ActivitySituation situation) {
        return switch (situation) {
            case FINISHED -> ReportTone.DONE;
            case AHEAD -> ReportTone.AHEAD;
            case ON_TRACK -> ReportTone.ON_TRACK;
            case BEHIND -> ReportTone.BEHIND;
            case NOT_DUE -> ReportTone.NOT_DUE;
            case UNPLANNED -> ReportTone.UNPLANNED;
        };
    }

    /** @param status nulo sin objetivo con que comparar */
    static String of(PlannedProgress.Status status) {
        return switch (status) {
            case null -> "Not planned";
            case AHEAD -> "Ahead";
            case ON_TRACK -> "On schedule";
            case BEHIND -> "Behind";
        };
    }
}
