package com.alejandro.mtoproduction.infrastructure.persistence.entity;

/**
 * A que perfiles aplica una actividad de perfil: no todos tienen cimentacion (en tunel, o fijados a un
 * muro), y solo algunos llevan anclaje o portico. Las actividades que no son de perfil aplican a todo lo
 * de su tipo.
 */
public enum WorkApplicability {
    ALL,
    WITH_FOUNDATION,
    /** Con macizo de anclaje. */
    WITH_ANCHORAGE,
    WITH_PORTAL,
    /** Donde se ancla la catenaria (compensada o a punto fijo): lo dicen sus codigos de anclaje. */
    WITH_TENSIONING,
    /** Un apoyo con poste y mensula: todo menos un soporte de catenaria rigida. */
    CONVENTIONAL,
    /** Un soporte de catenaria rigida, fijado al techo del tunel. */
    RIGID
}
