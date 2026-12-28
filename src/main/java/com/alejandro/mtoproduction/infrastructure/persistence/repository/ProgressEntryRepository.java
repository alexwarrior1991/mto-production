package com.alejandro.mtoproduction.infrastructure.persistence.repository;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.ProgressEntry;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.math.BigDecimal;
import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ProgressEntryRepository extends JpaRepository<ProgressEntry, UUID> {

    /** Las lineas de un parte, en el orden de la obra: por actividad y, dentro, por donde esta cada cosa. */
    @Query("""
            select entry from ProgressEntry entry
              join fetch entry.activity activity
              left join fetch entry.element element
              left join fetch entry.wireRun run
             where entry.report.id = :reportId
             order by activity.sortOrder, element.trackId, element.orderInTrack, element.kp, run.startKp, entry.id
            """)
    List<ProgressEntry> findByReport(@Param("reportId") UUID reportId);

    @Query("select count(entry) from ProgressEntry entry where entry.report.id = :reportId")
    long countByReport(@Param("reportId") UUID reportId);

    /** La linea que ya registro esa actividad sobre ese elemento, en cualquier parte o a mano: solo puede haber una. */
    @Query("""
            select entry from ProgressEntry entry left join fetch entry.report
             where entry.activity.id = :activityId and entry.element.id = :elementId
            """)
    Optional<ProgressEntry> findByActivityAndElement(@Param("activityId") UUID activityId, @Param("elementId") UUID elementId);

    /** Las actividades ya registradas sobre unos elementos: de ahi sale el aviso de la anterior sin hacer. */
    @Query("select entry.element.id, entry.activity.id from ProgressEntry entry where entry.element.id in :elementIds")
    List<Object[]> findDoneActivitiesOfElements(@Param("elementIds") Collection<UUID> elementIds);

    /** Los metros ya registrados de una actividad sobre un canton, en todos los partes y a mano. */
    @Query("""
            select coalesce(sum(entry.quantity), 0) from ProgressEntry entry
             where entry.activity.id = :activityId and entry.wireRun.id = :wireRunId
            """)
    BigDecimal sumOnWireRun(@Param("activityId") UUID activityId, @Param("wireRunId") UUID wireRunId);

    /** Lo mas que una actividad lleva registrado sobre un canton: de ahi no baja su longitud. */
    @Query(value = """
            select coalesce(max(metres), 0) from (
                select sum(quantity) as metres from progress_entry where wire_run_id = :wireRunId group by activity_id
            ) recorded
            """, nativeQuery = true)
    BigDecimal maxRecordedOnWireRun(@Param("wireRunId") UUID wireRunId);

    @Query("select count(entry) > 0 from ProgressEntry entry where entry.wireRun.id = :wireRunId")
    boolean existsOnWireRun(@Param("wireRunId") UUID wireRunId);
}
