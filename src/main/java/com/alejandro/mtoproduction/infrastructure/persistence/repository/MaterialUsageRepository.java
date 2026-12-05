package com.alejandro.mtoproduction.infrastructure.persistence.repository;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.MaterialUsage;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.UUID;

public interface MaterialUsageRepository extends JpaRepository<MaterialUsage, UUID> {

    /** Las lineas de material de un parte, en el orden en que se apuntaron. */
    @Query("select usage from MaterialUsage usage where usage.report.id = :reportId order by usage.createdAt, usage.id")
    List<MaterialUsage> findByReport(@Param("reportId") UUID reportId);
}
