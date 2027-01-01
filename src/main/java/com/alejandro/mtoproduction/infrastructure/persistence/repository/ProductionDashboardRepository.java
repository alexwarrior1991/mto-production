package com.alejandro.mtoproduction.infrastructure.persistence.repository;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.EnumMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Los partes y los equipos de un periodo, para el panel. Un parte es de un paquete y no de una via: de una via son los que
 * tienen alguna linea sobre algo suyo, y de sus horas, la parte de sus lineas que es de ella (las horas de un parte se
 * reparten a partes iguales entre sus lineas, como en Rendimientos).
 */
@Repository
@RequiredArgsConstructor
public class ProductionDashboardRepository {

    /** Los partes del ambito y del periodo, cada uno con la parte de el que toca al ambito ({@code share}, de 0 a 1). */
    private static final String REPORTS = """
            with scoped_report as (
                select report.id, report.team_id, report.status,
                       case when cast(:trackId as bigint) is null then 1
                            else lines.of_track::numeric / nullif(lines.total, 0) end as share
                  from daily_report report
                  cross join lateral (
                      select count(*) as total,
                             count(*) filter (where element.track_id = cast(:trackId as bigint) or run.track_id = cast(:trackId as bigint)) as of_track
                        from progress_entry entry
                        left join work_element element on element.id = entry.element_id
                        left join wire_run run on run.id = entry.wire_run_id
                       where entry.report_id = report.id
                  ) lines
                 where report.report_date between :from and :to
                   and (cast(:executionPackageId as bigint) is null or report.execution_package_id = cast(:executionPackageId as bigint))
                   and (cast(:trackId as bigint) is null or lines.of_track > 0)
            )
            """;

    private final JdbcClient jdbc;

    /** Lo que trabajo un equipo, en partes enviados y aprobados. */
    public record TeamWorkRow(UUID teamId, String code, String name, long reports, BigDecimal personHours) {
    }

    /** Cuantos partes hay en cada estado; el que no tiene ninguno no sale. */
    public Map<DailyReportStatus, Long> countReports(Long executionPackageId, Long trackId, LocalDate from, LocalDate to) {
        Map<DailyReportStatus, Long> counts = new EnumMap<>(DailyReportStatus.class);
        scoped(REPORTS + "select status::text as status, count(*) as reports from scoped_report group by status", executionPackageId, trackId, from, to)
                .query(row -> {
                    counts.put(DailyReportStatus.valueOf(row.getString("status")), row.getLong("reports"));
                });
        return counts;
    }

    /** El que mas horas puso, primero. */
    public List<TeamWorkRow> findTeamWork(Long executionPackageId, Long trackId, LocalDate from, LocalDate to) {
        return scoped(REPORTS + """
                select team.id, team.code, team.name, count(*) as reports,
                       coalesce(sum(report.share * (select sum(person.hours) from daily_report_person person where person.report_id = report.id)), 0)
                           as person_hours
                  from scoped_report report
                  join production_team team on team.id = report.team_id
                 where report.status in ('SUBMITTED', 'APPROVED')
                 group by team.id, team.code, team.name
                 order by person_hours desc, team.code
                """, executionPackageId, trackId, from, to)
                .query((row, index) -> new TeamWorkRow(row.getObject("id", UUID.class), row.getString("code"), row.getString("name"),
                        row.getLong("reports"), row.getBigDecimal("person_hours")))
                .list();
    }

    private JdbcClient.StatementSpec scoped(String sql, Long executionPackageId, Long trackId, LocalDate from, LocalDate to) {
        return jdbc.sql(sql)
                .param("executionPackageId", executionPackageId)
                .param("trackId", trackId)
                .param("from", from)
                .param("to", to);
    }
}
