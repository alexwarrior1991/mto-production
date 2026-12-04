package com.alejandro.mtoproduction.infrastructure.persistence.entity;

/**
 * A que perfiles aplica una actividad de perfil: no todos tienen cimentacion (en tunel, o fijados a un
 * muro), y solo algunos llevan anclaje o portico. Las actividades que no son de perfil aplican a todo lo
 * de su tipo.
 */
public enum WorkApplicability {
    ALL,
    WITH_FOUNDATION,
    WITH_ANCHORAGE,
    WITH_PORTAL
}
