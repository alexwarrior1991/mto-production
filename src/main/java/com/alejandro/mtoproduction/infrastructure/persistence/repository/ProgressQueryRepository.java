package com.alejandro.mtoproduction.infrastructure.persistence.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Collection;
import java.util.List;
import java.util.UUID;

/**
 * El avance, que no se guarda: se calcula. Una fila por actividad, via y paquete con cuanto hay que hacer
 * ({@code total}) y cuanto esta hecho ({@code done}); quien llama las suma por actividad, por via o por
 * paquete, y las pondera.
 *
 * <ul>
 *   <li>Sobre elementos: cuantos elementos activos del tipo de la actividad le aplican, y cuantos de ellos
 *       tienen su linea en un parte enviado o aprobado, o puesta a mano.</li>
 *   <li>Sobre cantones: los metros de los cantones activos, y los metros registrados en partes enviados o
 *       aprobados, o puestos a mano.</li>
 * </ul>
 *
 * <p>Es SQL a mano con {@link JdbcClient} y no JPQL: es una agregacion sobre cuatro tablas con un
 * {@code filter}, y devuelve cifras, no entidades.</p>
 */
@Repository
@RequiredArgsConstructor
public class ProgressQueryRepository {

    /**
     * Lo que cuenta: lo de un parte enviado o aprobado, y lo puesto a mano, que no es de ningun parte
     * ({@code progress_marking}). El parte se une con un {@code left join}.
     */
    static final String COUNTED = "(entry.report_id is null or report.status in ('SUBMITTED', 'APPROVED'))";

    /**
     * A que elementos aplica una actividad. WITH_TENSIONING lo dicen los codigos de anclaje del perfil, con la
     * misma regla que {@code WireRunPlanner.isCatenaryTermination}: uno que empiece por CP o FP, o un AnCW.
     */
    static final String APPLIES = """
            (activity.applicability = 'ALL'
             or (activity.applicability = 'WITH_FOUNDATION' and element.has_foundation)
             or (activity.applicability = 'WITH_ANCHORAGE' and element.has_anchorage)
             or (activity.applicability = 'WITH_PORTAL' and element.has_portal)
             or (activity.applicability = 'WITH_TENSIONING' and element.anchorage_codes ~* '(^|[,|])\\s*(cp|fp|an[0-9]*cw)')
             or (activity.applicability = 'CONVENTIONAL' and not element.rigid)
             or (activity.applicability = 'RIGID' and element.rigid))
            """;

    private static final String PROGRESS = """
            select activity.id as activity_id, element.track_id, element.execution_package_id,
                   count(*)::numeric as total,
                   count(*) filter (where exists (
                       select 1 from progress_entry entry left join daily_report report on report.id = entry.report_id
                        where entry.activity_id = activity.id and entry.element_id = element.id and %1$s))::numeric as done
              from work_activity activity
              join work_element element on element.type::text = activity.scope::text and element.enabled and %2$s
             where activity.active and activity.scope <> 'WIRE_RUN'
               and (cast(:executionPackageId as bigint) is null or element.execution_package_id = cast(:executionPackageId as bigint))
               and (cast(:trackId as bigint) is null or element.track_id = cast(:trackId as bigint))
             group by activity.id, element.track_id, element.execution_package_id
            union all
            select activity.id, run.track_id, package.execution_package_id,
                   sum(run.length_m) as total,
                   coalesce(sum((select sum(entry.quantity) from progress_entry entry
                                   left join daily_report report on report.id = entry.report_id
                                  where entry.activity_id = activity.id and entry.wire_run_id = run.id and %1$s)), 0) as done
              from work_activity activity
              join wire_run run on run.enabled and run.system::text = any(string_to_array(activity.wire_systems, ','))
              left join track_execution_package package on package.track_id = run.track_id
             where activity.active and activity.scope = 'WIRE_RUN'
               and (cast(:executionPackageId as bigint) is null or package.execution_package_id = cast(:executionPackageId as bigint))
               and (cast(:trackId as bigint) is null or run.track_id = cast(:trackId as bigint))
             group by activity.id, run.track_id, package.execution_package_id
            """.formatted(COUNTED, APPLIES);

    /** Lo que cuenta de {@link #PROGRESS}, con el dia de cada cosa: las mismas tablas y las mismas condiciones. */
    private static final String DONE = """
            select activity.id as activity_id, element.track_id, element.execution_package_id, report.report_date,
                   count(*)::numeric as quantity
              from progress_entry entry
              join work_activity activity on activity.id = entry.activity_id and activity.active and activity.scope <> 'WIRE_RUN'
              join work_element element on element.id = entry.element_id and element.type::text = activity.scope::text
                                       and element.enabled and %2$s
              left join daily_report report on report.id = entry.report_id
             where %1$s
               and (cast(:executionPackageId as bigint) is null or element.execution_package_id = cast(:executionPackageId as bigint))
               and (cast(:trackId as bigint) is null or element.track_id = cast(:trackId as bigint))
             group by activity.id, element.track_id, element.execution_package_id, report.report_date
            union all
            select activity.id, run.track_id, package.execution_package_id, report.report_date, sum(entry.quantity)
              from progress_entry entry
              join work_activity activity on activity.id = entry.activity_id and activity.active and activity.scope = 'WIRE_RUN'
              join wire_run run on run.id = entry.wire_run_id and run.enabled
                                and run.system::text = any(string_to_array(activity.wire_systems, ','))
              left join track_execution_package package on package.track_id = run.track_id
              left join daily_report report on report.id = entry.report_id
             where %1$s
               and (cast(:executionPackageId as bigint) is null or package.execution_package_id = cast(:executionPackageId as bigint))
               and (cast(:trackId as bigint) is null or run.track_id = cast(:trackId as bigint))
             group by activity.id, run.track_id, package.execution_package_id, report.report_date
            """.formatted(COUNTED, APPLIES);

    private final JdbcClient jdbc;

    /** Cuanto hay que hacer y cuanto esta hecho de una actividad en una via de un paquete. */
    public record ProgressRow(UUID activityId, Long trackId, Long executionPackageId, BigDecimal total, BigDecimal done) {
    }

    /** Lo hecho de una actividad en una via de un paquete un dia; {@code date} es nulo en lo puesto a mano, que no dice cuando. */
    public record DoneRow(UUID activityId, Long trackId, Long executionPackageId, LocalDate date, BigDecimal quantity) {

        /** Lo mismo, sin pasar de ese dia. */
        public DoneRow notAfter(LocalDate day) {
            return date == null || !date.isAfter(day) ? this : new DoneRow(activityId, trackId, executionPackageId, day, quantity);
        }
    }

    /**
     * Lo registrado sobre un elemento o un canton: en que parte, cuando y si ya cuenta. Lo puesto a mano no tiene
     * parte (ni codigo, ni fecha, ni estado) y dice su {@code markingId}; siempre cuenta.
     */
    public record RecordedRow(UUID entryId, UUID activityId, UUID elementId, UUID wireRunId, BigDecimal quantity, UUID reportId,
                              String reportCode, LocalDate reportDate, String reportStatus, BigDecimal fromKp, BigDecimal toKp,
                              UUID markingId) {
    }

    /** Lo que hizo un equipo de una actividad entre dos fechas. */
    public record TeamRow(UUID teamId, String teamCode, String teamName, UUID activityId, BigDecimal quantity, long days,
                          BigDecimal personHours) {
    }

    /** @param executionPackageId solo ese paquete, o todos si es nulo
     *  @param trackId            solo esa via, o todas si es nulo */
    public List<ProgressRow> findProgress(Long executionPackageId, Long trackId) {
        return jdbc.sql(PROGRESS)
                .param("executionPackageId", executionPackageId)
                .param("trackId", trackId)
                .query((row, index) -> new ProgressRow(row.getObject("activity_id", UUID.class), longOrNull(row.getObject("track_id")),
                        longOrNull(row.getObject("execution_package_id")), row.getBigDecimal("total"), row.getBigDecimal("done")))
                .list();
    }

    /** Lo que cuenta, dia a dia: sumado da el {@code done} de {@link #findProgress}. */
    public List<DoneRow> findDone(Long executionPackageId, Long trackId) {
        return jdbc.sql(DONE)
                .param("executionPackageId", executionPackageId)
                .param("trackId", trackId)
                .query((row, index) -> new DoneRow(row.getObject("activity_id", UUID.class), longOrNull(row.getObject("track_id")),
                        longOrNull(row.getObject("execution_package_id")), row.getObject("report_date", LocalDate.class), row.getBigDecimal("quantity")))
                .list();
    }

    /** Todo lo registrado sobre los elementos y los cantones de una via, tambien lo que esta en un borrador y lo puesto a mano. */
    public List<RecordedRow> findRecordedOnTrack(Long trackId) {
        return jdbc.sql("""
                        select entry.id, entry.activity_id, entry.element_id, entry.wire_run_id, entry.quantity, entry.from_kp, entry.to_kp,
                               entry.marking_id, report.id as report_id, report.code, report.report_date, report.status::text as status
                          from progress_entry entry
                          left join daily_report report on report.id = entry.report_id
                          left join work_element element on element.id = entry.element_id
                          left join wire_run run on run.id = entry.wire_run_id
                         where element.track_id = :trackId or run.track_id = :trackId
                         order by report.report_date nulls first, report.code, entry.id
                        """)
                .param("trackId", trackId)
                .query((row, index) -> new RecordedRow(row.getObject("id", UUID.class), row.getObject("activity_id", UUID.class),
                        row.getObject("element_id", UUID.class), row.getObject("wire_run_id", UUID.class), row.getBigDecimal("quantity"),
                        row.getObject("report_id", UUID.class), row.getString("code"), row.getObject("report_date", LocalDate.class),
                        row.getString("status"), row.getBigDecimal("from_kp"), row.getBigDecimal("to_kp"),
                        row.getObject("marking_id", UUID.class)))
                .list();
    }

    /**
     * Lo que hizo cada equipo de cada actividad en los partes enviados o aprobados entre dos fechas, incluidas:
     * la cantidad, en cuantos dias y con cuantas horas de persona. Las horas de un parte se reparten a partes
     * iguales entre sus lineas: un parte de una sola actividad le da todas sus horas. Lo puesto a mano no es de
     * ningun equipo y no sale aqui.
     */
    public List<TeamRow> findTeamPerformance(Long executionPackageId, LocalDate from, LocalDate to) {
        return jdbc.sql("""
                        select team.id as team_id, team.code, team.name, entry.activity_id,
                               sum(entry.quantity) as quantity,
                               count(distinct report.report_date) as days,
                               coalesce(sum(distinct_hours.hours), 0) as person_hours
                          from daily_report report
                          join production_team team on team.id = report.team_id
                          join progress_entry entry on entry.report_id = report.id
                          left join lateral (
                              select sum(person.hours) / nullif((select count(*) from progress_entry other
                                                                  where other.report_id = report.id), 0) as hours
                                from daily_report_person person where person.report_id = report.id
                          ) distinct_hours on true
                         where report.status in ('SUBMITTED', 'APPROVED')
                           and (cast(:executionPackageId as bigint) is null or report.execution_package_id = cast(:executionPackageId as bigint))
                           and (cast(:from as date) is null or report.report_date >= cast(:from as date))
                           and (cast(:to as date) is null or report.report_date <= cast(:to as date))
                         group by team.id, team.code, team.name, entry.activity_id
                         order by team.code, entry.activity_id
                        """)
                .param("executionPackageId", executionPackageId)
                .param("from", from)
                .param("to", to)
                .query((row, index) -> new TeamRow(row.getObject("team_id", UUID.class), row.getString("code"), row.getString("name"),
                        row.getObject("activity_id", UUID.class), row.getBigDecimal("quantity"), row.getLong("days"),
                        row.getBigDecimal("person_hours")))
                .list();
    }

    /** Cuantas lineas y cuantas horas de persona tiene cada parte de una pagina, en dos sentencias y no en una por parte. */
    public List<ReportCounts> countByReports(Collection<UUID> reportIds) {
        if (reportIds.isEmpty()) {
            return List.of();
        }
        return jdbc.sql("""
                        select report.id,
                               (select count(*) from progress_entry entry where entry.report_id = report.id) as entries,
                               (select count(*) from daily_report_person person where person.report_id = report.id) as people,
                               (select coalesce(sum(person.hours), 0) from daily_report_person person where person.report_id = report.id) as hours
                          from daily_report report
                         where report.id in (:ids)
                        """)
                .param("ids", reportIds)
                .query((row, index) -> new ReportCounts(row.getObject("id", UUID.class), row.getLong("entries"), row.getLong("people"),
                        row.getBigDecimal("hours")))
                .list();
    }

    public record ReportCounts(UUID reportId, long entries, long people, BigDecimal personHours) {
    }

    /**
     * El turno de quien mira si un paquete ha llegado a un hito, hasta el final de su transaccion. Sin el, dos
     * partes enviados a la vez que completan entre los dos una actividad se ven uno a otro en borrador, ninguno
     * cuenta el 100 % y el hito no se publica nunca.
     */
    public void lockMilestones(long executionPackageId) {
        jdbc.sql("select pg_advisory_xact_lock(hashtextextended(:key, 0))")
                .param("key", "mto-production:milestones:" + executionPackageId)
                .query((row, index) -> 0).list();
    }

    /**
     * Apunta un hito, una vez: {@code insert ... on conflict do nothing}, y su recuento de filas es la
     * respuesta. Dos partes que cierran a la vez la misma actividad en la misma via apuntan uno solo.
     *
     * @param reportId el parte que llego a el; nulo si se llego con lo puesto a mano, que no se publica
     * @return {@code true} si este es quien lo apunto, y por tanto quien lo publica
     */
    public boolean recordMilestone(String scope, long scopeId, UUID activityId, UUID reportId) {
        return jdbc.sql("""
                        insert into progress_milestone (scope, scope_id, activity_id, report_id)
                        values (:scope, :scopeId, :activityId, :reportId)
                        on conflict do nothing
                        """)
                .param("scope", scope)
                .param("scopeId", scopeId)
                .param("activityId", activityId)
                .param("reportId", reportId)
                .update() == 1;
    }

    /**
     * Olvida los hitos a los que se llego con lo puesto a mano, de esas actividades, en el paquete y en sus vias:
     * se acaba de quitar algo de ello, y si ya no estan al 100 % el parte que vuelva a completarlos lo dira. Los de
     * un parte no se tocan: ya se publicaron.
     */
    public void forgetManualMilestones(long executionPackageId, Collection<UUID> activityIds) {
        jdbc.sql("""
                        delete from progress_milestone milestone
                         where milestone.report_id is null
                           and milestone.activity_id = any(cast(:activityIds as uuid[]))
                           and ((milestone.scope = 'PACKAGE' and milestone.scope_id = :executionPackageId)
                             or (milestone.scope = 'TRACK' and milestone.scope_id in (
                                   select element.track_id from work_element element
                                    where element.execution_package_id = :executionPackageId and element.track_id is not null)))
                        """)
                .param("activityIds", arrayOf(activityIds))
                .param("executionPackageId", executionPackageId)
                .update();
    }

    /** Una lista como literal de array de PostgreSQL ({@code {a,b}}): asi una lista vacia tambien es SQL valido. */
    static String arrayOf(Collection<?> values) {
        return values.stream().map(String::valueOf).collect(java.util.stream.Collectors.joining(",", "{", "}"));
    }

    private static Long longOrNull(Object value) {
        return value == null ? null : ((Number) value).longValue();
    }
}
