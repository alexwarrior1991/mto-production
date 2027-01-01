package com.alejandro.mtoproduction.support;

import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.ActivityProgress;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.CurvePoint;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.MonthlyWork;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.Pace;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.PlaceProgress;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.Progress;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.ReportFigures;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.SituationCount;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.StageProgress;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.TeamWork;
import com.alejandro.mtoproduction.domain.model.ActivitySituation;
import com.alejandro.mtoproduction.domain.model.PlannedProgress;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkStage;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.Arrays;
import java.util.List;
import java.util.UUID;
import java.util.stream.IntStream;

/** Un panel ya calculado, el de la maqueta: el EP6 a 30 de diciembre, atrasado, con obra hasta julio. */
public final class DashboardSamples {

    public static final long PACKAGE_ID = 8L;
    public static final LocalDate FROM = LocalDate.parse("2026-03-02");
    public static final LocalDate TO = LocalDate.parse("2027-07-15");
    public static final LocalDate AS_OF = LocalDate.parse("2026-12-30");

    private static final String[] ACTUAL = {"0", "0.01", "0.02", "0.05", "0.08", "0.12", "0.16", "0.21", "0.26", "0.31", "0.3913"};
    private static final String[] PLANNED = {"0", "0.01", "0.03", "0.06", "0.1", "0.14", "0.19", "0.25", "0.32", "0.4", "0.4726", "0.475", "0.57", "0.66", "0.75",
            "0.83", "0.9", "0.97", "1"};

    private DashboardSamples() {
    }

    public static ProductionDashboardResponse dashboard() {
        List<ActivityProgress> activities = List.of(
                activity("SETTING_OUT", "Replanteo", WorkStage.FOUNDATION, WorkUnit.UNIT, "620", "620", "1", "0", ActivitySituation.FINISHED),
                activity("FOUNDATION_CONCRETE", "Hormigonado de macizo", WorkStage.FOUNDATION, WorkUnit.UNIT, "600", "570", "0.95", "-0.05", ActivitySituation.BEHIND),
                activity("POLE_ERECTION", "Izado de poste", WorkStage.POLE, WorkUnit.UNIT, "620", "347", "0.56", "-0.22", ActivitySituation.BEHIND),
                activity("CONTACT_WIRE_STRINGING", "Tendido de hilo de contacto", WorkStage.WIRING, WorkUnit.METRE, "36210.5", "3621.05", "0.1", "-0.12",
                        ActivitySituation.BEHIND),
                activity("EARTHING", "Puesta a tierra", WorkStage.POLE, WorkUnit.UNIT, "620", "0", "0", null, ActivitySituation.UNPLANNED));
        return new ProductionDashboardResponse(Instant.parse("2026-12-30T10:15:00Z"), FROM, TO, AS_OF, PACKAGE_ID, "EP6", null, null,
                progress("0.3913", "0.4726", "-0.0813"), new Pace(new BigDecimal("0.0622"), 90, LocalDate.parse("2027-10-20")), TO, curve(),
                List.of(new StageProgress(WorkStage.FOUNDATION, progress("0.98", "1", "-0.02")), new StageProgress(WorkStage.POLE, progress("0.37", "0.62", "-0.25")),
                        new StageProgress(WorkStage.WIRING, progress("0.1", "0.14", "-0.04"))),
                List.of(new PlaceProgress(PACKAGE_ID, "EP6", null, null, progress("0.3913", "0.4726", "-0.0813"))),
                List.of(track(56L, "TRACK 1", "0.57", "0.57", "0"), track(57L, "TRACK 2", "0.5", "0.57", "-0.07"), track(58L, null, "0.12", "0.38", "-0.26")),
                activities, situations(activities), new ReportFigures(167, 4, 6, 157, new BigDecimal("6980.00")),
                List.of(new TeamWork(UUID.randomUUID(), "EC-01", "Cimentaciones Norte", 61, new BigDecimal("2840.00")),
                        new TeamWork(UUID.randomUUID(), "EC-02", "Izado y montaje", 1, new BigDecimal("2310.50"))));
    }

    /** El de un paquete que acaba de llegar: nada que hacer, nada previsto y ningun parte. */
    public static ProductionDashboardResponse empty() {
        Progress nothing = new Progress(null, null, null, null);
        return new ProductionDashboardResponse(Instant.parse("2026-12-30T10:15:00Z"), AS_OF, AS_OF, AS_OF, 99L, null, null, null, nothing, null, null,
                List.of(new CurvePoint(AS_OF.minusDays(1), null, null), new CurvePoint(AS_OF, null, null)), List.of(), List.of(), List.of(), List.of(),
                situations(List.of()), new ReportFigures(0, 0, 0, 0, new BigDecimal("0.00")), List.of());
    }

    private static List<CurvePoint> curve() {
        List<LocalDate> days = IntStream.range(0, PLANNED.length).mapToObj(index -> {
            LocalDate monthEnd = YearMonth.from(FROM).plusMonths(index - 1L).atEndOfMonth();
            return index == 0 ? FROM.minusDays(1) : index == 10 ? AS_OF : index > 10 ? YearMonth.from(FROM).plusMonths(index - 2L).atEndOfMonth() : monthEnd;
        }).toList();
        return IntStream.range(0, PLANNED.length).mapToObj(index -> new CurvePoint(index == PLANNED.length - 1 ? TO : days.get(index),
                index < ACTUAL.length ? new BigDecimal(ACTUAL[index]) : null, new BigDecimal(PLANNED[index]))).toList();
    }

    private static Progress progress(String ratio, String planned, String gap) {
        return new Progress(new BigDecimal(ratio), planned == null ? null : new BigDecimal(planned), gap == null ? null : new BigDecimal(gap),
                planned == null ? null : PlannedProgress.status(new BigDecimal(ratio), new BigDecimal(planned)));
    }

    private static PlaceProgress track(long id, String name, String ratio, String planned, String gap) {
        return new PlaceProgress(PACKAGE_ID, "EP6", id, name, progress(ratio, planned, gap));
    }

    private static ActivityProgress activity(String code, String name, WorkStage stage, WorkUnit unit, String total, String done, String ratio, String gap,
                                             ActivitySituation situation) {
        boolean planned = gap != null;
        String expected = planned ? new BigDecimal(ratio).subtract(new BigDecimal(gap)).toPlainString() : null;
        BigDecimal monthly = new BigDecimal(done).movePointLeft(1);
        List<MonthlyWork> months = IntStream.rangeClosed(3, 12).mapToObj(month -> new MonthlyWork(YearMonth.of(2026, month), monthly,
                planned ? monthly.multiply(new BigDecimal("1.2")) : null)).toList();
        return new ActivityProgress(code, name, stage, unit, new BigDecimal(total), new BigDecimal(done), BigDecimal.ZERO, progress(ratio, expected, gap),
                situation, planned ? FROM : null, planned ? TO : null, months);
    }

    private static List<SituationCount> situations(List<ActivityProgress> activities) {
        return Arrays.stream(ActivitySituation.values()).map(situation -> new SituationCount(situation,
                activities.stream().filter(activity -> activity.situation() == situation).count())).toList();
    }
}
