package com.alejandro.mtoproduction.infrastructure.persistence.specification;

import java.util.Locale;

/** Lo que comparten las specifications. */
final class Specifications {

    private Specifications() {
    }

    /** El patron de un {@code like} sin distinguir mayusculas, con sus comodines escapados; nulo si no hay texto. */
    static String containsPattern(String text) {
        if (text == null || text.isBlank()) {
            return null;
        }
        String escaped = text.trim().toLowerCase(Locale.ROOT).replace("\\", "\\\\").replace("%", "\\%").replace("_", "\\_");
        return "%" + escaped + "%";
    }
}
