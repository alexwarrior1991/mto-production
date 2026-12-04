package com.alejandro.mtoproduction.infrastructure.persistence.repository;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.ActivityTarget;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

public interface ActivityTargetRepository extends JpaRepository<ActivityTarget, UUID> {

    /** Todos, con su actividad: son pocos (paquetes por actividades). */
    @Query("""
            select target from ActivityTarget target join fetch target.activity activity
             order by target.executionPackageId, activity.sortOrder, activity.code
            """)
    List<ActivityTarget> findAllWithActivity();

    @Query("""
            select target from ActivityTarget target join fetch target.activity
             where target.executionPackageId = :executionPackageId and target.activity.id = :activityId
            """)
    Optional<ActivityTarget> findOne(@Param("executionPackageId") Long executionPackageId, @Param("activityId") UUID activityId);
}
