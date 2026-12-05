package com.alejandro.mtoproduction.infrastructure.persistence.entity;

/**
 * El estado de un parte diario: {@code DRAFT -> SUBMITTED -> APPROVED}. Rechazar uno enviado lo devuelve a
 * borrador con su motivo; uno aprobado ya no cambia.
 */
public enum DailyReportStatus {
    DRAFT,
    SUBMITTED,
    APPROVED;

    /** Solo un borrador se edita: sus datos, sus personas y sus lineas. */
    public boolean isEditable() {
        return this == DRAFT;
    }

    /** Lo que registra cuenta en el avance: enviado o aprobado. */
    public boolean counts() {
        return this != DRAFT;
    }
}
