package com.alejandro.mtoproduction.application.dto.report;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.ReportPersonRole;

import java.math.BigDecimal;
import java.util.UUID;

/** Una persona de un parte, tal como era ese dia. */
public record ReportPersonResponse(UUID personId, String code, String fullName, String username, ReportPersonRole role, BigDecimal hours) {
}
