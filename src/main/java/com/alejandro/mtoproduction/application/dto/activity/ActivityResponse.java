package com.alejandro.mtoproduction.application.dto.activity;

import com.alejandro.mtoproduction.application.dto.common.AuditMetadataResponse;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkApplicability;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkScope;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireSystem;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkStage;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;

import java.math.BigDecimal;
import java.util.List;
import java.util.UUID;

/** Una actividad del catalogo: sobre que se mide, en que unidad, a que aplica y cuanto pesa en el total. */
public record ActivityResponse(
        UUID id,
        String code,
        String name,
        Integer sortOrder,
        WorkScope scope,
        WorkApplicability applicability,
        WorkUnit unit,
        BigDecimal weight,
        Boolean active,
        Long version,
        AuditMetadataResponse audit,
        /** La fase de la obra a la que pertenece: lo que pinta el mapa de produccion. */
        WorkStage stage,
        /** A que sistemas de tendido aplica, si se mide sobre un canton; vacio si no. */
        List<WireSystem> wireSystems
) {
}
