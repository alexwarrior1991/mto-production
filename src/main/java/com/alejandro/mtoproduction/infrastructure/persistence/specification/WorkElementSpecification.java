package com.alejandro.mtoproduction.infrastructure.persistence.specification;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElement;
import com.alejandro.mtoproduction.infrastructure.persistence.entity.WorkElementType;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public final class WorkElementSpecification {

    private WorkElementSpecification() {
    }

    public static Specification<WorkElement> filter(String search, WorkElementType type, Long trackId, Long executionPackageId,
                                                    Boolean enabled) {
        return (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            String pattern = Specifications.containsPattern(search);
            if (pattern != null) {
                predicates.add(builder.like(builder.lower(root.get("code")), pattern, '\\'));
            }
            if (type != null) {
                predicates.add(builder.equal(root.get("type"), type));
            }
            if (trackId != null) {
                predicates.add(builder.equal(root.get("trackId"), trackId));
            }
            if (executionPackageId != null) {
                predicates.add(builder.equal(root.get("executionPackageId"), executionPackageId));
            }
            if (enabled != null) {
                predicates.add(builder.equal(root.get("enabled"), enabled));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }
}
