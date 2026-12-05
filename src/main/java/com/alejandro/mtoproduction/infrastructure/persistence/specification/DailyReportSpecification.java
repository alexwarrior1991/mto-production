package com.alejandro.mtoproduction.infrastructure.persistence.specification;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReport;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.DailyReportStatus;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkShift;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

public final class DailyReportSpecification {

    private DailyReportSpecification() {
    }

    /** Los dos extremos de las fechas, incluidos. */
    public static Specification<DailyReport> filter(String search, UUID teamId, Long executionPackageId, DailyReportStatus status,
                                                    WorkShift shift, LocalDate from, LocalDate to) {
        return (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            String pattern = Specifications.containsPattern(search);
            if (pattern != null) {
                predicates.add(builder.like(builder.lower(root.get("code")), pattern, '\\'));
            }
            if (teamId != null) {
                predicates.add(builder.equal(root.get("team").get("id"), teamId));
            }
            if (executionPackageId != null) {
                predicates.add(builder.equal(root.get("executionPackageId"), executionPackageId));
            }
            if (status != null) {
                predicates.add(builder.equal(root.get("status"), status));
            }
            if (shift != null) {
                predicates.add(builder.equal(root.get("shift"), shift));
            }
            if (from != null) {
                predicates.add(builder.greaterThanOrEqualTo(root.get("reportDate"), from));
            }
            if (to != null) {
                predicates.add(builder.lessThanOrEqualTo(root.get("reportDate"), to));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }
}
