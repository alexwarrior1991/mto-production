package com.alejandro.mtoproduction.infrastructure.web.controller;

/** Las rutas de la API, en un solo sitio: las comparten los controladores, la seguridad y los tests. */
public final class ProductionApiPaths {

    public static final String BASE = "/api/v1/production";

    /** El avance: por actividad, por via y por equipo. Solo lectura. */
    public static final String PROGRESS = BASE + "/progress";
    /** El avance puesto a mano, sin parte diario. */
    public static final String MARKINGS = PROGRESS + "/markings";
    /** {@code /tracks/{trackId}/progress}: la matriz elemento por actividad de una via. */
    public static final String TRACKS = BASE + "/tracks";
    public static final String DAILY_REPORTS = BASE + "/daily-reports";
    public static final String WIRE_RUNS = BASE + "/wire-runs";
    public static final String ACTIVITIES = BASE + "/activities";
    public static final String TARGETS = BASE + "/targets";
    /** Los cantones que saldrian de los anclajes de una via: una lectura, no guarda nada. */
    public static final String WIRE_RUN_PROPOSALS = WIRE_RUNS + "/proposals";
    /** Lo que hay que construir, tal como llego de mto-configuration. Solo lectura. */
    public static final String ELEMENTS = BASE + "/elements";
    /** Los equipos de construccion, tal como llegaron de mto-resources. Solo lectura. */
    public static final String TEAMS = BASE + "/teams";
    /** La flota, tal como llego de mto-resources. Solo lectura. */
    public static final String VEHICLES = BASE + "/vehicles";

    private ProductionApiPaths() {
    }
}
