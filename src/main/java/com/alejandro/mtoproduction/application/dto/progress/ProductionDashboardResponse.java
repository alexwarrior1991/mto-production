package com.alejandro.mtoproduction.application.dto.progress;

import com.alejandro.mtoproduction.domain.model.ActivitySituation;
import com.alejandro.mtoproduction.domain.model.PlannedProgress;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkStage;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.UUID;

/**
 * El panel de produccion: como avanza la obra, un paquete o una via en un periodo. Las cifras ya vienen calculadas: quien
 * lo pinta solo dibuja. Las fracciones van de 0 a 1.
 *
 * <p>Ejemplo, recortado:</p>
 * <pre>{@code
 * {"from": "2026-03-02", "to": "2027-07-15", "asOf": "2026-12-30", "executionPackageId": 8, "executionPackageName": "EP6",
 *  "progress": {"ratio": 0.3913, "plannedRatio": 0.4726, "gap": -0.0813, "status": "BEHIND"},
 *  "pace": {"ratioPerMonth": 0.0622, "days": 90, "expectedEnd": "2027-10-20"}, "plannedEnd": "2027-07-15", ...}
 * }</pre>
 *
 * @param asOf       el dia al que se cuenta lo hecho: el ultimo del periodo, u hoy si acaba despues
 * @param pace       nulo si todavia no hay de que sacar un ritmo
 * @param plannedEnd cuando acaba la ultima actividad, segun sus objetivos; nulo sin ninguno
 * @param curve      lo real y lo previsto la vispera del periodo, cada fin de mes, hoy y el ultimo dia
 * @param byPackage  solo trae varios sin paquete ni via elegidos
 * @param byTrack    en el orden de su paquete y de su nombre; lo que no es de ninguna via va con {@code trackId} nulo
 * @param activities las que tienen algo que hacer, en el orden del catalogo
 * @param situations cuantas actividades hay en cada situacion, tambien las que tienen cero
 */
public record ProductionDashboardResponse(
        Instant generatedAt,
        LocalDate from,
        LocalDate to,
        LocalDate asOf,
        Long executionPackageId,
        String executionPackageName,
        Long trackId,
        String trackName,
        Progress progress,
        Pace pace,
        LocalDate plannedEnd,
        List<CurvePoint> curve,
        List<StageProgress> byStage,
        List<PlaceProgress> byPackage,
        List<PlaceProgress> byTrack,
        List<ActivityProgress> activities,
        List<SituationCount> situations,
        ReportFigures reports,
        List<TeamWork> teams
) {

    /**
     * Lo que lleva y lo que deberia llevar.
     *
     * @param plannedRatio nulo si ninguna de sus actividades tiene objetivo
     * @param gap          lo real menos lo previsto, de las actividades que tienen objetivo; negativo, atrasada
     */
    public record Progress(BigDecimal ratio, BigDecimal plannedRatio, BigDecimal gap, PlannedProgress.Status status) {
    }

    /**
     * @param ratioPerMonth lo que gana al mes
     * @param days          de los ultimos cuantos dias sale
     * @param expectedEnd   cuando acabaria a ese paso; nulo si no avanza o ya esta acabada
     */
    public record Pace(BigDecimal ratioPerMonth, int days, LocalDate expectedEnd) {
    }

    /** @param ratio nulo despues de {@code asOf}: todavia no ha pasado */
    public record CurvePoint(LocalDate date, BigDecimal ratio, BigDecimal plannedRatio) {
    }

    public record StageProgress(WorkStage stage, Progress progress) {
    }

    /** El avance de un paquete ({@code trackId} nulo) o de una via. Sin nombre guardado, quien lo pinta usa el id. */
    public record PlaceProgress(Long executionPackageId, String executionPackageName, Long trackId, String trackName, Progress progress) {
    }

    /**
     * @param undated de lo hecho, lo puesto a mano, que no dice cuando y no sale en {@code months}
     * @param months  lo hecho y lo previsto cada mes del periodo que ya ha empezado
     */
    public record ActivityProgress(String code, String name, WorkStage stage, WorkUnit unit, BigDecimal total, BigDecimal done, BigDecimal undated,
                                   Progress progress, ActivitySituation situation, LocalDate plannedStart, LocalDate plannedEnd,
                                   List<MonthlyWork> months) {
    }

    /** @param planned nulo si la actividad no tiene objetivo */
    public record MonthlyWork(YearMonth month, BigDecimal done, BigDecimal planned) {
    }

    public record SituationCount(ActivitySituation situation, long activities) {
    }

    /**
     * Los partes del periodo. {@code draft + submitted + approved = total}.
     *
     * @param submitted   los que esperan a que alguien los apruebe
     * @param personHours las horas de los enviados y aprobados
     */
    public record ReportFigures(long total, long draft, long submitted, long approved, BigDecimal personHours) {
    }

    /**
     * Lo que trabajo un equipo en el periodo, en partes enviados y aprobados. De una via, solo los partes que la tocan, y de
     * sus horas la parte de sus lineas que es de ella.
     */
    public record TeamWork(UUID teamId, String code, String name, long reports, BigDecimal personHours) {
    }
}
