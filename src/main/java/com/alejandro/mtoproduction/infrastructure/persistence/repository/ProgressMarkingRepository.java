package com.alejandro.mtoproduction.infrastructure.persistence.repository;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.namedparam.MapSqlParameterSource;
import org.springframework.jdbc.core.namedparam.NamedParameterJdbcTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.sql.Array;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.Arrays;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository.APPLIES;
import static com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository.COUNTED;
import static com.alejandro.mtoproduction.infrastructure.persistence.repository.ProgressQueryRepository.arrayOf;

/**
 * El avance puesto a mano: las marcas ({@code progress_marking}) y sus lineas de {@code progress_entry}. Es la unica
 * puerta a esas lineas, y todo es SQL nativo: marcar un paquete entero son miles de filas, y que un elemento no se
 * haga dos veces lo decide la sentencia ({@code on conflict do nothing}), no leer y luego escribir. Envers no lo ve:
 * el rastro de lo puesto a mano es su marca.
 *
 * <p>A que aplica cada actividad es {@code APPLIES}, la misma regla con la que se cuenta.</p>
 */
@Repository
@RequiredArgsConstructor
public class ProgressMarkingRepository {

    /** Lo elegido: en el paquete, en esas vias (o en todas) y sobre esos elementos (o sobre todos), con lo que cuelga de un poste. */
    private static final String SELECTED = """
            element.execution_package_id = :executionPackageId
               and (cardinality(cast(:trackIds as bigint[])) = 0 or element.track_id = any(cast(:trackIds as bigint[])))
               and (:everyElement or element.id = any(cast(:elementIds as uuid[]))
                    or (element.type in ('CANTILEVER', 'DISCONNECTOR') and element.parent_source_id in (
                          select pole.source_entity_id from work_element pole
                           where pole.type = 'PROFILE' and pole.id = any(cast(:elementIds as uuid[])))))
            """;

    private final JdbcClient jdbc;
    private final NamedParameterJdbcTemplate batches;

    /** @param elementIds nulo, todos */
    public record Selection(long executionPackageId, Collection<Long> trackIds, Collection<UUID> activityIds, Collection<UUID> elementIds) {
    }

    /** Una marca puesta o quitada: de que actividad, en que via y cuanto. */
    public record ChangedRow(UUID activityId, Long trackId, BigDecimal quantity) {
    }

    /** Como esta una actividad en lo elegido. */
    public record StatusRow(UUID activityId, BigDecimal total, BigDecimal done, BigDecimal draft, BigDecimal manual) {
    }

    /** Un canton de los elegidos. */
    public record RunRow(UUID id, Long trackId, BigDecimal startKp, BigDecimal endKp, BigDecimal lengthM, String system) {
    }

    /** Lo registrado de una actividad sobre un canton. */
    public record RunEntryRow(UUID activityId, UUID wireRunId, BigDecimal quantity, BigDecimal fromKp, BigDecimal toKp) {
    }

    /** Unos metros por marcar sobre un canton. */
    public record RunMark(UUID activityId, UUID wireRunId, BigDecimal quantity, BigDecimal fromKp, BigDecimal toKp) {
    }

    /** Una marca, con lo que le queda puesto. */
    public record MarkingRow(UUID id, long executionPackageId, List<Long> trackIds, List<String> activityCodes, String notes, int elements,
                             BigDecimal metres, int remainingElements, BigDecimal remainingMetres, Instant createdAt, String createdBy,
                             Instant undoneAt, String undoneBy) {
    }

    /**
     * El turno de quien marca o desmarca en un paquete, hasta el final de su transaccion: dos a la vez que quitan y
     * ponen lo mismo en distinto orden se esperarian uno a otro. Un parte no lo toma: con el lo decide el indice unico.
     */
    public void lockMarkings(long executionPackageId) {
        jdbc.sql("select pg_advisory_xact_lock(hashtextextended(:key, 0))")
                .param("key", "mto-production:markings:" + executionPackageId)
                .query((row, index) -> 0).list();
    }

    public UUID create(long executionPackageId, String notes, String actor) {
        return jdbc.sql("""
                        insert into progress_marking (execution_package_id, notes, created_by)
                        values (:executionPackageId, :notes, :actor) returning id
                        """)
                .param("executionPackageId", executionPackageId)
                .param("notes", notes)
                .param("actor", actor)
                .query(UUID.class)
                .single();
    }

    /** Apunta en la marca lo que de verdad marco. */
    public void complete(UUID id, Collection<Long> trackIds, Collection<String> activityCodes, int elements, BigDecimal metres) {
        jdbc.sql("""
                        update progress_marking
                           set track_ids = cast(:trackIds as bigint[]), activity_codes = cast(:activityCodes as text[]),
                               marked_elements = :elements, marked_metres = :metres
                         where id = :id
                        """)
                .param("trackIds", arrayOf(trackIds))
                .param("activityCodes", arrayOf(activityCodes))
                .param("elements", elements)
                .param("metres", metres)
                .param("id", id)
                .update();
    }

    /** Quita una marca recien creada que no marco nada. */
    public void discard(UUID id) {
        jdbc.sql("delete from progress_marking where id = :id").param("id", id).update();
    }

    /**
     * Marca lo que falta: una linea por actividad y elemento elegido al que aplica y que no la tiene, en ningun parte
     * ni a mano. Se inserta por actividad y elemento, en el mismo orden en que un parte registra los suyos.
     */
    public List<ChangedRow> markElements(UUID markingId, Selection selection, String actor) {
        return bind(jdbc.sql("""
                        with marked as (
                            insert into progress_entry (marking_id, activity_id, element_id, quantity, created_by, updated_by)
                            select :markingId, activity.id, element.id, 1, :actor, :actor
                              from work_activity activity
                              join work_element element on element.type::text = activity.scope::text and element.enabled and %s
                             where activity.id = any(cast(:activityIds as uuid[])) and activity.scope <> 'WIRE_RUN' and %s
                             order by activity.id, element.id
                            on conflict (activity_id, element_id) where element_id is not null do nothing
                            returning activity_id, element_id)
                        select marked.activity_id, element.track_id, count(*)::numeric as quantity
                          from marked join work_element element on element.id = marked.element_id
                         group by marked.activity_id, element.track_id
                        """.formatted(APPLIES, SELECTED)), selection)
                .param("markingId", markingId)
                .param("actor", actor)
                .query(ProgressMarkingRepository::changed)
                .list();
    }

    /** Desmarca lo puesto a mano sobre lo elegido, este activo o no. Lo de un parte no se toca. */
    public List<ChangedRow> clearElements(Selection selection) {
        return bind(jdbc.sql("""
                        with cleared as (
                            delete from progress_entry entry
                             using work_element element
                             where element.id = entry.element_id and entry.marking_id is not null
                               and entry.activity_id = any(cast(:activityIds as uuid[])) and %s
                            returning entry.activity_id, element.track_id)
                        select activity_id, track_id, count(*)::numeric as quantity from cleared group by activity_id, track_id
                        """.formatted(SELECTED)), selection)
                .query(ProgressMarkingRepository::changed)
                .list();
    }

    /** Como esta cada actividad de las que se miden sobre elementos, en lo elegido. */
    public List<StatusRow> statusOfElements(Selection selection) {
        return bind(jdbc.sql("""
                        select activity.id as activity_id, count(*)::numeric as total,
                               count(*) filter (where entry.id is not null and %s)::numeric as done,
                               count(*) filter (where report.status = 'DRAFT')::numeric as draft,
                               count(*) filter (where entry.marking_id is not null)::numeric as manual
                          from work_activity activity
                          join work_element element on element.type::text = activity.scope::text and element.enabled and %s
                          left join progress_entry entry on entry.activity_id = activity.id and entry.element_id = element.id
                          left join daily_report report on report.id = entry.report_id
                         where activity.id = any(cast(:activityIds as uuid[])) and activity.scope <> 'WIRE_RUN' and %s
                         group by activity.id
                        """.formatted(COUNTED, APPLIES, SELECTED)), selection)
                .query(ProgressMarkingRepository::status)
                .list();
    }

    /** Lo mismo de las que se miden en metros, sobre los cantones que se digan. */
    public List<StatusRow> statusOfWireRuns(Collection<UUID> activityIds, Collection<UUID> wireRunIds) {
        return jdbc.sql("""
                        select activity.id as activity_id, sum(run.length_m) as total, coalesce(sum(recorded.done), 0) as done,
                               coalesce(sum(recorded.draft), 0) as draft, coalesce(sum(recorded.manual), 0) as manual
                          from work_activity activity
                          join wire_run run on run.enabled and run.system::text = any(string_to_array(activity.wire_systems, ','))
                          left join lateral (
                              select sum(entry.quantity) filter (where %s) as done,
                                     sum(entry.quantity) filter (where report.status = 'DRAFT') as draft,
                                     sum(entry.quantity) filter (where entry.marking_id is not null) as manual
                                from progress_entry entry
                                left join daily_report report on report.id = entry.report_id
                               where entry.activity_id = activity.id and entry.wire_run_id = run.id
                          ) recorded on true
                         where activity.id = any(cast(:activityIds as uuid[])) and activity.scope = 'WIRE_RUN'
                           and run.id = any(cast(:wireRunIds as uuid[]))
                         group by activity.id
                        """.formatted(COUNTED))
                .param("activityIds", arrayOf(activityIds))
                .param("wireRunIds", arrayOf(wireRunIds))
                .query(ProgressMarkingRepository::status)
                .list();
    }

    /**
     * Los cantones activos de unas vias de un paquete, o solo los que se digan.
     *
     * @param wireRunIds nulo, todos
     * @param forUpdate  con sus filas bloqueadas, por id: la suma de metros no pasa de su longitud, como en un parte
     */
    public List<RunRow> findWireRuns(long executionPackageId, Collection<Long> trackIds, Collection<UUID> wireRunIds, boolean forUpdate) {
        return jdbc.sql("""
                        select run.id, run.track_id, run.start_kp, run.end_kp, run.length_m, run.system::text as system
                          from wire_run run
                         where run.enabled
                           and exists (select 1 from track_execution_package package
                                        where package.track_id = run.track_id and package.execution_package_id = :executionPackageId)
                           and (cardinality(cast(:trackIds as bigint[])) = 0 or run.track_id = any(cast(:trackIds as bigint[])))
                           and (:everyRun or run.id = any(cast(:wireRunIds as uuid[])))
                         order by run.id
                        """ + (forUpdate ? " for update of run" : ""))
                .param("executionPackageId", executionPackageId)
                .param("trackIds", arrayOf(trackIds))
                .param("everyRun", wireRunIds == null)
                .param("wireRunIds", arrayOf(wireRunIds == null ? List.of() : wireRunIds))
                .query((row, index) -> new RunRow(row.getObject("id", UUID.class), row.getLong("track_id"), row.getBigDecimal("start_kp"),
                        row.getBigDecimal("end_kp"), row.getBigDecimal("length_m"), row.getString("system")))
                .list();
    }

    /** Todo lo registrado de unas actividades sobre unos cantones, en cualquier parte y a mano. */
    public List<RunEntryRow> findRunEntries(Collection<UUID> activityIds, Collection<UUID> wireRunIds) {
        return jdbc.sql("""
                        select activity_id, wire_run_id, quantity, from_kp, to_kp from progress_entry
                         where activity_id = any(cast(:activityIds as uuid[])) and wire_run_id = any(cast(:wireRunIds as uuid[]))
                        """)
                .param("activityIds", arrayOf(activityIds))
                .param("wireRunIds", arrayOf(wireRunIds))
                .query((row, index) -> new RunEntryRow(row.getObject("activity_id", UUID.class), row.getObject("wire_run_id", UUID.class),
                        row.getBigDecimal("quantity"), row.getBigDecimal("from_kp"), row.getBigDecimal("to_kp")))
                .list();
    }

    /** Apunta los metros que faltan. Quien llama tiene bloqueados sus cantones y ya sabe que caben. */
    public void markWireRuns(UUID markingId, List<RunMark> marks, String actor) {
        batches.batchUpdate("""
                insert into progress_entry (marking_id, activity_id, wire_run_id, quantity, from_kp, to_kp, created_by, updated_by)
                values (:markingId, :activityId, :wireRunId, :quantity, :fromKp, :toKp, :actor, :actor)
                """, marks.stream().map(mark -> new MapSqlParameterSource()
                .addValue("markingId", markingId)
                .addValue("activityId", mark.activityId())
                .addValue("wireRunId", mark.wireRunId())
                .addValue("quantity", mark.quantity())
                .addValue("fromKp", mark.fromKp())
                .addValue("toKp", mark.toKp())
                .addValue("actor", actor)).toArray(MapSqlParameterSource[]::new));
    }

    /** Quita los metros puestos a mano de unas actividades sobre unos cantones. */
    public List<ChangedRow> clearWireRuns(Collection<UUID> activityIds, Collection<UUID> wireRunIds) {
        return jdbc.sql("""
                        with cleared as (
                            delete from progress_entry entry
                             using wire_run run
                             where run.id = entry.wire_run_id and entry.marking_id is not null
                               and entry.activity_id = any(cast(:activityIds as uuid[]))
                               and entry.wire_run_id = any(cast(:wireRunIds as uuid[]))
                            returning entry.activity_id, run.track_id, entry.quantity)
                        select activity_id, track_id, sum(quantity) as quantity from cleared group by activity_id, track_id
                        """)
                .param("activityIds", arrayOf(activityIds))
                .param("wireRunIds", arrayOf(wireRunIds))
                .query(ProgressMarkingRepository::changed)
                .list();
    }

    /**
     * Deshace una marca: quita lo que quede de ella.
     *
     * @return las actividades de las que quito algo
     */
    public List<UUID> removeEntriesOf(UUID markingId) {
        return jdbc.sql("""
                        with removed as (delete from progress_entry where marking_id = :id returning activity_id)
                        select distinct activity_id from removed
                        """)
                .param("id", markingId)
                .query(UUID.class)
                .list();
    }

    /** @return 0 si ya estaba deshecha */
    public int markUndone(UUID markingId, Instant at, String actor) {
        return jdbc.sql("update progress_marking set undone_at = :at, undone_by = :actor where id = :id and undone_at is null")
                .param("at", Timestamp.from(at))
                .param("actor", actor)
                .param("id", markingId)
                .update();
    }

    public Optional<MarkingRow> findMarking(UUID id) {
        return jdbc.sql(MARKING + " where marking.id = :id").param("id", id).query(ProgressMarkingRepository::marking).optional();
    }

    /** Lo marcado, lo mas reciente primero; de un paquete, o de todos si es nulo. */
    public List<MarkingRow> findMarkings(Long executionPackageId, int limit, long offset) {
        return jdbc.sql(MARKING + """
                         where (cast(:executionPackageId as bigint) is null or marking.execution_package_id = cast(:executionPackageId as bigint))
                         order by marking.created_at desc, marking.id
                         limit :limit offset :offset
                        """)
                .param("executionPackageId", executionPackageId)
                .param("limit", limit)
                .param("offset", offset)
                .query(ProgressMarkingRepository::marking)
                .list();
    }

    public long countMarkings(Long executionPackageId) {
        return jdbc.sql("""
                        select count(*) from progress_marking
                         where (cast(:executionPackageId as bigint) is null or execution_package_id = cast(:executionPackageId as bigint))
                        """)
                .param("executionPackageId", executionPackageId)
                .query(Long.class)
                .single();
    }

    /** Las vias de un paquete con postes y sin ningun canton de catenaria activo; solo de las que se digan, si se dicen. */
    public List<Long> findTracksWithoutWireRuns(long executionPackageId, Collection<Long> trackIds) {
        return jdbc.sql("""
                        select package.track_id from track_execution_package package
                         where package.execution_package_id = :executionPackageId
                           and (cardinality(cast(:trackIds as bigint[])) = 0 or package.track_id = any(cast(:trackIds as bigint[])))
                           and not exists (select 1 from wire_run run
                                            where run.track_id = package.track_id and run.enabled and run.system in ('FLEXIBLE', 'TRAMWAY', 'RIGID'))
                         order by package.track_id
                        """)
                .param("executionPackageId", executionPackageId)
                .param("trackIds", arrayOf(trackIds))
                .query(Long.class)
                .list();
    }

    private static final String MARKING = """
            select marking.*, remaining.elements as remaining_elements, remaining.metres as remaining_metres
              from progress_marking marking
              left join lateral (
                  select count(*) filter (where entry.element_id is not null) as elements,
                         coalesce(sum(entry.quantity) filter (where entry.wire_run_id is not null), 0) as metres
                    from progress_entry entry where entry.marking_id = marking.id
              ) remaining on true
            """;

    private static JdbcClient.StatementSpec bind(JdbcClient.StatementSpec statement, Selection selection) {
        return statement
                .param("executionPackageId", selection.executionPackageId())
                .param("trackIds", arrayOf(selection.trackIds()))
                .param("activityIds", arrayOf(selection.activityIds()))
                .param("everyElement", selection.elementIds() == null)
                .param("elementIds", arrayOf(selection.elementIds() == null ? List.of() : selection.elementIds()));
    }

    private static ChangedRow changed(ResultSet row, int index) throws SQLException {
        long track = row.getLong("track_id");
        return new ChangedRow(row.getObject("activity_id", UUID.class), row.wasNull() ? null : track, row.getBigDecimal("quantity"));
    }

    private static StatusRow status(ResultSet row, int index) throws SQLException {
        return new StatusRow(row.getObject("activity_id", UUID.class), row.getBigDecimal("total"), row.getBigDecimal("done"),
                row.getBigDecimal("draft"), row.getBigDecimal("manual"));
    }

    private static MarkingRow marking(ResultSet row, int index) throws SQLException {
        Timestamp undoneAt = row.getTimestamp("undone_at");
        return new MarkingRow(row.getObject("id", UUID.class), row.getLong("execution_package_id"), list(row.getArray("track_ids"), Long.class),
                list(row.getArray("activity_codes"), String.class), row.getString("notes"), row.getInt("marked_elements"),
                row.getBigDecimal("marked_metres"), row.getInt("remaining_elements"), row.getBigDecimal("remaining_metres"),
                row.getTimestamp("created_at").toInstant(), row.getString("created_by"), undoneAt == null ? null : undoneAt.toInstant(),
                row.getString("undone_by"));
    }

    private static <T> List<T> list(Array array, Class<T> type) throws SQLException {
        return Arrays.stream((Object[]) array.getArray()).map(type::cast).toList();
    }
}
