package com.alejandro.mtoproduction.infrastructure.persistence.entity;

/**
 * La fase de la obra a la que pertenece una actividad: lo que el mapa de produccion pinta. De un poste, su
 * cimentacion, el poste en si y sus mensulas; de un canton, el tendido; de un seccionador o un aislador, el
 * equipo. Va ligada a sobre que se mide la actividad (un {@code CHECK} del esquema).
 */
public enum WorkStage {
    /** El replanteo y los macizos. */
    FOUNDATION,
    /** El poste: izado, portico, vestido, equipos de compensacion, puesta a tierra. */
    POLE,
    CANTILEVER,
    /** Lo que se mide en metros sobre un canton. */
    WIRING,
    /** Seccionadores y aisladores. */
    EQUIPMENT
}
