package com.alejandro.mtoproduction.application.dto.progress;

import java.math.BigDecimal;
import java.util.List;

/** El avance de una via: su total ponderado y cada actividad que tiene algo que hacer en ella. */
public record TrackProgressSummaryResponse(
        Long trackId,
        Long executionPackageId,
        BigDecimal ratio,
        List<ActivityCount> activities
) {

    public record ActivityCount(String activityCode, BigDecimal total, BigDecimal done, BigDecimal ratio) {
    }
}
