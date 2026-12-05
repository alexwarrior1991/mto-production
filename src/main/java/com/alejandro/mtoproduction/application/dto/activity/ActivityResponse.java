package com.alejandro.mtoproduction.application.dto.activity;

import com.alejandro.mtoproduction.application.dto.common.AuditMetadataResponse;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkApplicability;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkScope;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkUnit;

import java.math.BigDecimal;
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
        AuditMetadataResponse audit
) {
}
