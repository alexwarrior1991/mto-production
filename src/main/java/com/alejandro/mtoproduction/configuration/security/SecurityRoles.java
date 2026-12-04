package com.alejandro.mtoproduction.configuration.security;

/**
 * Roles de cliente de Keycloak que comprueba esta API, ya normalizados a autoridad de Spring.
 *
 * <p>Son los nombres que declara {@code keycloak/mto-production-partial-import.json} en
 * mayusculas y con guion bajo: {@code production-read} llega como {@code ROLE_PRODUCTION_READ}.
 * Un rol que se anade aqui sin anadirlo alli no lo tiene nadie y todo responde 403. Ninguno implica
 * a otro: los compone el perfil (lo fija {@code ApiAuthorizationRulesTest}).</p>
 */
public final class SecurityRoles {

    private SecurityRoles() {
    }

    /** Consulta del avance, los partes diarios, los cantones, el catalogo de actividades y los objetivos. */
    public static final String PRODUCTION_READ = "PRODUCTION_READ";

    /** Alta y modificacion de los partes diarios y de sus lineas, y enviarlos. */
    public static final String PRODUCTION_WRITE = "PRODUCTION_WRITE";

    /**
     * Aprobar y rechazar partes, y mantener los cantones, el catalogo de actividades y los objetivos.
     * Siempre junto con {@link #PRODUCTION_WRITE}: quien supervisa tambien escribe, y la regla de la
     * cadena pide los dos.
     */
    public static final String PRODUCTION_SUPERVISE = "PRODUCTION_SUPERVISE";

    /** Borrar algo entero: un parte en borrador, un canton, un objetivo. Quitar una linea de un parte es de quien escribe. */
    public static final String PRODUCTION_DELETE = "PRODUCTION_DELETE";

    /** Lectura de los endpoints de Actuator. */
    public static final String OPS_METRICS = "OPS_METRICS";

    /** Operaciones de Actuator que modifican estado: el redrive del outbox. */
    public static final String OPS_WRITE = "OPS_WRITE";
}
