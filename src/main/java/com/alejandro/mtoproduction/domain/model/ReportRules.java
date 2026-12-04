package com.alejandro.mtoproduction.domain.model;

import java.util.Optional;

/**
 * Las transiciones de un parte diario: {@code DRAFT -> SUBMITTED -> APPROVED}, y de enviado otra vez a
 * borrador al rechazarlo. Devuelven el motivo en vez de lanzar: quien llama decide el 409.
 */
public final class ReportRules {

    public static final String DRAFT = "DRAFT";
    public static final String SUBMITTED = "SUBMITTED";
    public static final String APPROVED = "APPROVED";

    private ReportRules() {
    }

    /** Solo un borrador se edita: sus datos, sus personas y sus lineas. */
    public static Optional<String> editViolation(String status) {
        return DRAFT.equals(status) ? Optional.empty()
                : Optional.of("a report that is %s cannot be changed: only a draft can".formatted(status));
    }

    /** Se envia un borrador que cuenta algo: una linea de avance, o por que no se pudo trabajar. */
    public static Optional<String> submitViolation(String status, long entries, String incidents) {
        if (!DRAFT.equals(status)) {
            return Optional.of("a report that is %s cannot be submitted: only a draft can".formatted(status));
        }
        if (entries == 0 && (incidents == null || incidents.isBlank())) {
            return Optional.of("an empty report cannot be submitted: record what was done, or say in the incidents why nothing was");
        }
        return Optional.empty();
    }

    public static Optional<String> approveViolation(String status) {
        return SUBMITTED.equals(status) ? Optional.empty()
                : Optional.of("a report that is %s cannot be approved: only a submitted one can".formatted(status));
    }

    /** Se rechaza un parte enviado, diciendo por que; uno aprobado ya no vuelve atras. */
    public static Optional<String> rejectViolation(String status) {
        return SUBMITTED.equals(status) ? Optional.empty()
                : Optional.of("a report that is %s cannot be rejected: only a submitted one can".formatted(status));
    }
}
