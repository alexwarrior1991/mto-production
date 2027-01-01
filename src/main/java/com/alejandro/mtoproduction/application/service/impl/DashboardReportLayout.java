package com.alejandro.mtoproduction.application.service.impl;

import com.alejandro.mtoproduction.application.dto.export.ReportDocument;
import com.alejandro.mtoproduction.application.dto.export.ReportDocument.Appendix;
import com.alejandro.mtoproduction.application.dto.export.ReportDocument.Column;
import com.alejandro.mtoproduction.application.dto.export.ReportDocument.FigureRow;
import com.alejandro.mtoproduction.application.dto.export.ReportDocument.FigureSlot;
import com.alejandro.mtoproduction.application.dto.export.ReportDocument.Table;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Bars;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Donut;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Orientation;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.ProgressBar;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.ProgressBars;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.ProgressCurve;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Series;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Slice;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Tile;
import com.alejandro.mtoproduction.application.dto.export.ReportFigure.Tiles;
import com.alejandro.mtoproduction.application.dto.export.ReportTone;
import com.alejandro.mtoproduction.application.dto.export.ReportValue;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.ActivityProgress;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.MonthlyWork;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.Pace;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.PlaceProgress;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.Progress;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.ReportFigures;
import com.alejandro.mtoproduction.application.dto.progress.ProductionDashboardResponse.TeamWork;
import com.alejandro.mtoproduction.domain.model.ActivitySituation;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.function.Function;
import java.util.stream.Stream;

/**
 * El panel impreso: las mismas cifras y graficas que la pantalla y, detras, las tablas con todo. En el .xlsx cada grafica es
 * de Excel sobre sus datos, y las tablas van en su hoja.
 */
final class DashboardReportLayout {

    private static final String REPORT = "production-dashboard";
    private static final String TITLE = "Production dashboard";
    private static final String SHEET = "Dashboard";

    /** Lo que cabe en una grafica de barras sin que las filas se peguen; la tabla las trae todas. */
    private static final int MAX_BARS = 12;
    /** Las actividades que enseñan lo hecho cada mes: las que caben en una fila. En la pantalla se elige una. */
    private static final int MAX_MONTHLY = 3;
    private static final int WIDE = 5;
    private static final int NARROW = 3;

    private static final DateTimeFormatter MONTH = DateTimeFormatter.ofPattern("MMM yy", Locale.ENGLISH);
    private static final DateTimeFormatter LONG_MONTH = DateTimeFormatter.ofPattern("MMM yyyy", Locale.ENGLISH);

    private final ProductionDashboardResponse dashboard;
    private final LocalDateTime generatedAt;

    private DashboardReportLayout(ProductionDashboardResponse dashboard, LocalDateTime generatedAt) {
        this.dashboard = dashboard;
        this.generatedAt = generatedAt;
    }

    /** @param generatedAt ya en la zona de los informes */
    static ReportDocument of(ProductionDashboardResponse dashboard, LocalDateTime generatedAt) {
        return new DashboardReportLayout(dashboard, generatedAt).document();
    }

    private ReportDocument document() {
        String executionPackage = dashboard.executionPackageId() == null ? null
                : ReportLabels.executionPackage(dashboard.executionPackageId(), dashboard.executionPackageName());
        String track = dashboard.trackId() == null ? null : ReportLabels.track(dashboard.trackId(), dashboard.trackName());
        return new ReportDocument(
                ReportLayouts.fileBaseName(REPORT, dashboard.from().toString(), dashboard.to().toString(), executionPackage, track), SHEET, TITLE,
                ReportLayouts.subtitle(executionPackage == null && track == null ? "All packages" : executionPackage, track,
                        ReportLayouts.period(dashboard.from(), dashboard.to()), "progress as of " + ReportLayouts.day(dashboard.asOf())),
                generatedAt, figures(), appendices());
    }

    // ------------------------------------------------------------------------------------ figuras

    private List<FigureRow> figures() {
        List<FigureRow> rows = new ArrayList<>(List.of(
                FigureRow.of(new FigureSlot(tiles(), 1)),
                FigureRow.of(new FigureSlot(curve(), WIDE), new FigureSlot(byStage(), NARROW)),
                FigureRow.of(new FigureSlot(byPlace(), WIDE), new FigureSlot(situations(), NARROW)),
                FigureRow.of(new FigureSlot(furthestBehind(), WIDE), new FigureSlot(reports(), NARROW))));
        List<FigureSlot> monthly = mostDone().map(activity -> new FigureSlot(doneByMonth(activity), 1)).toList();
        if (!monthly.isEmpty()) {
            rows.add(new FigureRow(monthly));
        }
        rows.add(FigureRow.of(new FigureSlot(teams(), 1)));
        return rows;
    }

    private Tiles tiles() {
        Progress progress = dashboard.progress();
        ReportFigures reports = dashboard.reports();
        return new Tiles("Summary", List.of(
                new Tile("Progress", ReportLayouts.percent(progress.ratio()), "planned by now: " + ReportLayouts.percent(progress.plannedRatio())),
                new Tile("Against the plan", points(progress.gap()), progress.gap() == null ? "nothing planned" : ReportLabels.of(progress.status())),
                paceTile(dashboard.pace()),
                new Tile("Planned end", month(dashboard.plannedEnd()), dashboard.pace() == null || dashboard.pace().expectedEnd() == null ? "no end at this pace"
                        : "at this pace, " + month(dashboard.pace().expectedEnd())),
                new Tile("Reports to approve", String.valueOf(reports.submitted()), "of " + reports.total() + " in the period"),
                new Tile("Hours worked", ReportLayouts.grouped(reports.personHours()), "by " + dashboard.teams().size() + " teams")));
    }

    private static Tile paceTile(Pace pace) {
        return new Tile("Pace", pace == null ? "-" : points(pace.ratioPerMonth()), pace == null ? "no reports yet" : "a month, over the last " + pace.days() + " days");
    }

    private ProgressCurve curve() {
        return new ProgressCurve("Cumulative progress: actual and planned", dashboard.curve().stream()
                .map(point -> new ReportFigure.CurvePoint(point.date(), point.ratio(), point.plannedRatio())).toList(), dashboard.asOf());
    }

    private ProgressBars byStage() {
        return new ProgressBars("Progress by stage", dashboard.byStage().stream().map(stage -> bar(ReportLabels.of(stage.stage()), stage.progress())).toList());
    }

    /** Por paquete si hay varios; si no, por via. */
    private ProgressBars byPlace() {
        boolean byPackage = dashboard.byPackage().size() > 1;
        List<PlaceProgress> places = byPackage ? dashboard.byPackage() : dashboard.byTrack();
        return new ProgressBars(titleOf("Progress by " + (byPackage ? "package" : "track"), places.size()), places.stream().limit(MAX_BARS)
                .map(place -> bar(byPackage ? packageOf(place) : ReportLabels.track(place.trackId(), place.trackName()), place.progress())).toList());
    }

    private static ProgressBar bar(String name, Progress progress) {
        return new ProgressBar(name, progress.ratio(), progress.plannedRatio());
    }

    private Donut situations() {
        return new Donut("Activities by situation", String.valueOf(dashboard.activities().size()), "activities", dashboard.situations().stream()
                .filter(row -> row.situation() != ActivitySituation.UNPLANNED || row.activities() > 0)
                .map(row -> new Slice(ReportLabels.of(row.situation()), row.activities(), ReportLabels.toneOf(row.situation()))).toList());
    }

    private Donut reports() {
        ReportFigures reports = dashboard.reports();
        return new Donut("Daily reports of the period", String.valueOf(reports.total()), "reports", List.of(
                new Slice("Approved", reports.approved(), ReportTone.APPROVED),
                new Slice("To be approved", reports.submitted(), ReportTone.SUBMITTED),
                new Slice("Draft", reports.draft(), ReportTone.DRAFT)));
    }

    /** Las que van por detras de lo previsto, la peor primero: lo hecho y lo que le falta, en puntos. */
    private Bars furthestBehind() {
        List<ActivityProgress> behind = dashboard.activities().stream().filter(activity -> activity.situation() == ActivitySituation.BEHIND)
                .sorted(Comparator.comparing(activity -> activity.progress().gap())).toList();
        List<ActivityProgress> shown = behind.stream().limit(MAX_BARS).toList();
        return new Bars(titleOf("Activities furthest behind, in %", behind.size()), Orientation.HORIZONTAL, true,
                shown.stream().map(activity -> ReportLabels.activity(activity.code())).toList(), List.of(
                series("Done", ReportTone.DONE, shown, activity -> activity.progress().ratio().movePointRight(2)),
                series("Behind", ReportTone.BEHIND, shown, activity -> activity.progress().gap().negate().movePointRight(2))),
                shown.stream().map(activity -> ReportLayouts.percent(activity.progress().ratio()) + " of "
                        + ReportLayouts.percent(activity.progress().plannedRatio())).toList());
    }

    private Stream<ActivityProgress> mostDone() {
        Function<ActivityProgress, BigDecimal> share = activity -> activity.months().stream().map(MonthlyWork::done).reduce(BigDecimal.ZERO, BigDecimal::add)
                .divide(activity.total(), 4, RoundingMode.HALF_UP);
        return dashboard.activities().stream().filter(activity -> share.apply(activity).signum() > 0)
                .sorted(Comparator.comparing(share).reversed()).limit(MAX_MONTHLY);
    }

    private static Bars doneByMonth(ActivityProgress activity) {
        List<MonthlyWork> months = activity.months();
        List<Series> series = new ArrayList<>();
        if (months.stream().anyMatch(month -> month.planned() != null)) {
            series.add(series("Planned", ReportTone.PLANNED, months, MonthlyWork::planned));
        }
        series.add(series("Done", ReportTone.DONE, months, MonthlyWork::done));
        return new Bars(ReportLabels.activity(activity.code()) + " by month, in " + ReportLabels.of(activity.unit()), Orientation.VERTICAL, false,
                months.stream().map(month -> MONTH.format(month.month())).toList(), series, List.of());
    }

    private Bars teams() {
        List<TeamWork> shown = dashboard.teams().stream().limit(MAX_BARS).toList();
        return new Bars(titleOf("Person-hours by team", dashboard.teams().size()), Orientation.HORIZONTAL, false,
                shown.stream().map(DashboardReportLayout::teamOf).toList(), List.of(series("Hours", ReportTone.DONE, shown, TeamWork::personHours)),
                shown.stream().map(team -> ReportLayouts.grouped(team.personHours()) + " h, " + team.reports() + (team.reports() == 1 ? " report" : " reports"))
                        .toList());
    }

    private static <T> Series series(String name, ReportTone tone, List<T> rows, Function<T, BigDecimal> value) {
        return new Series(name, tone, rows.stream().map(value).map(figure -> figure.setScale(0, RoundingMode.HALF_UP).longValueExact()).toList());
    }

    private static String titleOf(String title, int rows) {
        return rows <= MAX_BARS ? title : title + " (first " + MAX_BARS + " of " + rows + ")";
    }

    // ------------------------------------------------------------------------------------- tablas

    /** En papel, el avance de cada via y de cada actividad; lo demas, que las graficas ya dicen con sus cifras, en el .xlsx. */
    private List<Appendix> appendices() {
        return List.of(
                new Appendix("Progress by activity", activityTable(), true),
                new Appendix("Progress by track", progressTable("Track", dashboard.byTrack(), DashboardReportLayout::trackOf, PlaceProgress::progress), true),
                new Appendix("Progress by package", progressTable("Package", dashboard.byPackage(), DashboardReportLayout::packageOf, PlaceProgress::progress),
                        dashboard.byPackage().size() > 1),
                new Appendix("Progress by stage", progressTable("Stage", dashboard.byStage(), stage -> ReportLabels.of(stage.stage()),
                        ProductionDashboardResponse.StageProgress::progress), false),
                new Appendix("Done by month", monthTable(), false),
                new Appendix("Teams", new Table(List.of(new Column("Team", 14), new Column("Reports", 7), new Column("Person-hours", 7)), dashboard.teams().stream()
                        .map(team -> List.of(ReportValue.text(teamOf(team)), ReportValue.count(team.reports()), ReportValue.decimal(team.personHours(), 2)))
                        .toList()), false));
    }

    private Table activityTable() {
        return new Table(List.of(new Column("Activity", 16), new Column("Stage", 9), new Column("Unit", 5), new Column("Total", 7), new Column("Done", 7),
                new Column("Marked by hand", 0), new Column("Progress", 7), new Column("Planned", 7), new Column("Difference (points)", 8),
                new Column("Situation", 9), new Column("Planned start", 9), new Column("Planned end", 9)),
                dashboard.activities().stream().map(DashboardReportLayout::activityRow).toList());
    }

    private static List<ReportValue> activityRow(ActivityProgress activity) {
        int decimals = switch (activity.unit()) {
            case UNIT -> 0;
            case METRE -> 1;
        };
        Progress progress = activity.progress();
        return List.of(ReportValue.text(ReportLabels.activity(activity.code())), ReportValue.text(ReportLabels.of(activity.stage())),
                ReportValue.text(ReportLabels.of(activity.unit())), ReportValue.decimal(activity.total(), decimals),
                ReportValue.decimal(activity.done(), decimals), ReportValue.decimal(activity.undated(), decimals), ReportValue.ratio(progress.ratio()),
                ReportValue.ratio(progress.plannedRatio()), difference(progress), ReportValue.text(ReportLabels.of(activity.situation())),
                ReportValue.date(activity.plannedStart()), ReportValue.date(activity.plannedEnd()));
    }

    private static <T> Table progressTable(String first, List<T> rows, Function<T, String> name, Function<T, Progress> progress) {
        return new Table(List.of(new Column(first, 16), new Column("Progress", 7), new Column("Planned", 7), new Column("Difference (points)", 8),
                new Column("Situation", 9)), rows.stream().map(row -> progressRow(name.apply(row), progress.apply(row))).toList());
    }

    private static List<ReportValue> progressRow(String name, Progress progress) {
        return List.of(ReportValue.text(name), ReportValue.ratio(progress.ratio()), ReportValue.ratio(progress.plannedRatio()), difference(progress),
                ReportValue.text(ReportLabels.of(progress.status())));
    }

    private static ReportValue difference(Progress progress) {
        return progress.gap() == null ? ReportValue.EMPTY : ReportValue.decimal(progress.gap().movePointRight(2), 1);
    }

    private Table monthTable() {
        return new Table(List.of(new Column("Activity", 16), new Column("Month", 7), new Column("Unit", 5), new Column("Done", 7), new Column("Planned", 7)),
                dashboard.activities().stream().flatMap(activity -> activity.months().stream().map(month -> List.of(
                        ReportValue.text(ReportLabels.activity(activity.code())), ReportValue.text(month.month().toString()),
                        ReportValue.text(ReportLabels.of(activity.unit())), ReportValue.decimal(month.done(), 1), ReportValue.decimal(month.planned(), 1))))
                        .toList());
    }

    // ------------------------------------------------------------------------------------- textos

    private static String packageOf(PlaceProgress place) {
        return ReportLabels.executionPackage(place.executionPackageId(), place.executionPackageName());
    }

    private static String trackOf(PlaceProgress place) {
        return ReportLayouts.subtitle(packageOf(place), ReportLabels.track(place.trackId(), place.trackName()));
    }

    private static String teamOf(TeamWork team) {
        return ReportLayouts.subtitle(team.code(), team.name());
    }

    private static String month(LocalDate day) {
        return day == null ? "-" : LONG_MONTH.format(day);
    }

    /** Una diferencia entre porcentajes, en puntos y con su signo: «-8.1 pts». */
    private static String points(BigDecimal ratio) {
        return ratio == null ? "-" : (ratio.signum() > 0 ? "+" : "") + ReportLayouts.decimal(ratio.movePointRight(2), 1) + " pts";
    }
}
