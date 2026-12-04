package com.alejandro.mtoproduction.infrastructure.persistence.entity;

/**
 * Sobre que se mide una actividad: un elemento de {@code mto-configuration}, en unidades, o un canton,
 * en metros.
 */
public enum WorkScope {
    PROFILE(WorkElementType.PROFILE),
    CANTILEVER(WorkElementType.CANTILEVER),
    /** El tramo de hilo entre dos anclajes: se mide en metros y admite parciales. */
    WIRE_RUN(null),
    DISCONNECTOR(WorkElementType.DISCONNECTOR),
    SECTION_INSULATOR(WorkElementType.SECTION_INSULATOR);

    private final WorkElementType elementType;

    WorkScope(WorkElementType elementType) {
        this.elementType = elementType;
    }

    /** El tipo de elemento sobre el que se mide; nulo en un canton. */
    public WorkElementType elementType() {
        return elementType;
    }

    public boolean isWireRun() {
        return this == WIRE_RUN;
    }
}
