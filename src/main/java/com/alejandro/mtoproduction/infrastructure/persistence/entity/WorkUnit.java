package com.alejandro.mtoproduction.infrastructure.persistence.entity;

/** En que se mide una actividad: en unidades (un poste, una mensula) o en metros de un canton. */
public enum WorkUnit {
    UNIT,
    METRE;

    public static WorkUnit of(WorkScope scope) {
        return scope.isWireRun() ? METRE : UNIT;
    }
}
