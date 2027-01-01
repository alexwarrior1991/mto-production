package com.alejandro.mtoproduction.application.service.impl;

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
import com.alejandro.mtoproduction.domain.model.WorkPace;
import com.alejandro.mtoproduction.domain.model.WorkPeriod;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportStatus;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkActivity;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;
import com.alejandro.mtoproduction.infrastructure.persistence.repository.ProductionDashboardRepository.TeamWorkRow;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.time.temporal.ChronoUnit;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.function.Function;
import java.util.stream.Collectors;

/** Da la forma del panel a lo leido de un ambito y un periodo. Las cuentas del avance son de {@link WorkProgress}. */
final class ProductionDashboardAssembler {

    private static final int HOURS_SCALE = 2;

    private final WorkData data;
    private final WorkProgress works;
    private final InfrastructureNames names;
    private final WorkPeriod period;
    /** El dia al que se cuenta lo hecho. */
    private final LocalDate asOf;

    ProductionDashboardAssembler(WorkData data, InfrastructureNames names, WorkPeriod period, LocalDate today) {
        this.data = data;
        this.works = data.progress();
        this.names = names;
        this.period = period;
        this.asOf = period.asOf(today);
    }

    ProductionDashboardResponse assemble(Instant generatedAt, WorkPlace scope, Map<DailyReportStatus, Long> reports, List<TeamWorkRow> teams) {
        List<ActivityProgress> activities = works.withWork().stream().map(this::activity).toList();
        return new ProductionDashboardResponse(generatedAt, period.from(), period.to(), asOf,
                scope.executionPackageId(), names.ofPackage(scope.executionPackageId()), scope.trackId(), names.ofTrack(scope.trackId()),
                progress(works), pace().map(pace -> new Pace(pace.ratioPerMonth(), pace.days(), pace.expectedEnd())).orElse(null),
                works.plannedEnd().orElse(null), curve(), byStage(), places(data.byPackage()), places(data.byTrack()), activities,
                situations(activities), reportFigures(reports, teams), teams.stream().map(ProductionDashboardAssembler::teamWork).toList());
    }

    private Progress progress(WorkProgress progress) {
        return new Progress(progress.ratio(asOf), progress.plannedRatio(asOf), progress.gap(asOf), progress.status(asOf));
    }

    /** De los ultimos dias o, si el primer parte es mas reciente, de los que han pasado desde la vispera de el. */
    private Optional<WorkPace> pace() {
        return works.firstDoneDay().filter(first -> !first.isAfter(asOf)).flatMap(first -> {
            int days = (int) Math.min(WorkPace.WINDOW_DAYS, ChronoUnit.DAYS.between(first, asOf) + 1);
            return WorkPace.of(works.ratio(asOf.minusDays(days)), works.ratio(asOf), asOf, days);
        });
    }

    private List<CurvePoint> curve() {
        return period.milestones(asOf).stream()
                .map(day -> new CurvePoint(day, day.isAfter(asOf) ? null : works.ratio(day), works.plannedRatio(day)))
                .toList();
    }

    private List<StageProgress> byStage() {
        return works.byStage().entrySet().stream().map(stage -> new StageProgress(stage.getKey(), progress(stage.getValue()))).toList();
    }

    private List<PlaceProgress> places(Map<WorkPlace, WorkProgress> places) {
        return places.entrySet().stream()
                .filter(place -> !place.getValue().withWork().isEmpty())
                .sorted(Map.Entry.comparingByKey(names.byName()))
                .map(place -> new PlaceProgress(place.getKey().executionPackageId(), names.ofPackage(place.getKey().executionPackageId()),
                        place.getKey().trackId(), names.ofTrack(place.getKey().trackId()), progress(place.getValue())))
                .toList();
    }

    private ActivityProgress activity(ActivityWork work) {
        WorkActivity activity = work.activity();
        BigDecimal done = work.done(asOf);
        BigDecimal plannedRatio = work.plannedRatio(asOf);
        return new ActivityProgress(activity.getCode(), activity.getName(), activity.getStage(), WorkUnit.of(activity.getScope()),
                work.total(), done, work.undated(), progress(new WorkProgress(List.of(work))), ActivitySituation.of(work.total(), done, plannedRatio),
                work.isPlanned() ? work.plannedStart().orElse(null) : null, work.isPlanned() ? work.plannedEnd().orElse(null) : null,
                period.monthsUntil(asOf).stream().map(month -> monthlyWork(work, month)).toList());
    }

    /** Del primero y del ultimo mes, solo los dias que son del periodo. */
    private MonthlyWork monthlyWork(ActivityWork work, YearMonth month) {
        LocalDate first = month.atDay(1).isBefore(period.from()) ? period.from() : month.atDay(1);
        LocalDate last = month.atEndOfMonth().isAfter(asOf) ? asOf : month.atEndOfMonth();
        return new MonthlyWork(month, work.done(first, last), work.planned(first, last));
    }

    private static List<SituationCount> situations(List<ActivityProgress> activities) {
        Map<ActivitySituation, Long> counts = activities.stream().map(ActivityProgress::situation)
                .collect(Collectors.groupingBy(Function.identity(), Collectors.counting()));
        return Arrays.stream(ActivitySituation.values()).map(situation -> new SituationCount(situation, counts.getOrDefault(situation, 0L))).toList();
    }

    private static ReportFigures reportFigures(Map<DailyReportStatus, Long> reports, List<TeamWorkRow> teams) {
        return new ReportFigures(reports.values().stream().mapToLong(Long::longValue).sum(), reports.getOrDefault(DailyReportStatus.DRAFT, 0L),
                reports.getOrDefault(DailyReportStatus.SUBMITTED, 0L), reports.getOrDefault(DailyReportStatus.APPROVED, 0L),
                hours(teams.stream().map(TeamWorkRow::personHours).reduce(BigDecimal.ZERO, BigDecimal::add)));
    }

    private static TeamWork teamWork(TeamWorkRow team) {
        return new TeamWork(team.teamId(), team.code(), team.name(), team.reports(), hours(team.personHours()));
    }

    private static BigDecimal hours(BigDecimal hours) {
        return hours.setScale(HOURS_SCALE, RoundingMode.HALF_UP);
    }
}
