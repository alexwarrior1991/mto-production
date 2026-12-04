package com.alejandro.mtoproduction.infrastructure.persistence.specification;

import com.alejandro.mtoproduction.infrastructure.persistence.entity.WireRun;
import jakarta.persistence.criteria.Predicate;
import org.springframework.data.jpa.domain.Specification;

import java.util.ArrayList;
import java.util.List;

public final class WireRunSpecification {

    private WireRunSpecification() {
    }

    public static Specification<WireRun> filter(String search, Long trackId, Boolean enabled) {
        return (root, query, builder) -> {
            List<Predicate> predicates = new ArrayList<>();
            String pattern = Specifications.containsPattern(search);
            if (pattern != null) {
                predicates.add(builder.like(builder.lower(root.get("code")), pattern, '\\'));
            }
            if (trackId != null) {
                predicates.add(builder.equal(root.get("trackId"), trackId));
            }
            if (enabled != null) {
                predicates.add(builder.equal(root.get("enabled"), enabled));
            }
            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }
}
