package com.alejandro.mtoproduction.infrastructure.persistence.repository;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkActivity;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

/** El catalogo de actividades: pocas filas, que se leen enteras y en su orden. */
public interface WorkActivityRepository extends JpaRepository<WorkActivity, UUID> {

    Optional<WorkActivity> findByCode(String code);

    List<WorkActivity> findAllByOrderBySortOrderAscCodeAsc();
}
