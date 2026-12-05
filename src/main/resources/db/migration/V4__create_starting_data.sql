-- Los datos de partida del control de produccion (docs/03-database.md):
--
--   * work_element: QUE hay que construir. La foto de los perfiles, mensulas, seccionadores y aisladores
--     de mto-configuration. Solo la escriben sus manejadores de datos maestros, con SQL nativo.
--   * production_team: QUIEN construye. La foto de los equipos de construccion de mto-resources.
--   * work_activity: el catalogo de actividades, en su orden habitual de montaje.
--   * wire_run: el canton, el tramo de hilo entre dos anclajes. Es de este servicio.

-- ---------------------------------------------------------------------------------------------------
-- work_element
-- ---------------------------------------------------------------------------------------------------

CREATE TYPE work_element_type AS ENUM ('PROFILE', 'CANTILEVER', 'DISCONNECTOR', 'SECTION_INSULATOR');

CREATE TABLE work_element (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    type work_element_type NOT NULL,
    -- El id de mto-configuration. Solo no vale de clave: se repite entre perfil, mensula, seccionador y
    -- aislador, que alli son tablas distintas (mto-maintenance tuvo que corregirlo en su V26).
    source_entity_id bigint NOT NULL,
    -- Lo que ve la persona: el profileId de un perfil, el nombre de un seccionador o de un aislador, el
    -- tipo de una mensula.
    code varchar(150) NOT NULL,
    track_id bigint,
    execution_package_id bigint,
    station_id bigint,
    -- En metros, como en mto-configuration; un poste de antes del origen va en negativo.
    kp numeric(12, 3),
    order_in_track integer,
    -- El perfil (id de mto-configuration) de una mensula, o del poste en el que esta un seccionador.
    parent_source_id bigint,
    -- Lo que decide que actividades aplican a un perfil.
    has_foundation boolean NOT NULL DEFAULT false,
    has_anchorage boolean NOT NULL DEFAULT false,
    has_portal boolean NOT NULL DEFAULT false,
    foundation_code varchar(100),
    pole_type_code varchar(100),
    portal_code varchar(100),
    -- Los codigos de anclaje y de seccionamiento del perfil, separados por comas: de ellos sale la
    -- propuesta de cantones.
    anchorage_codes varchar(500),
    sectioning_codes varchar(500),
    profile_status varchar(40),
    enabled boolean NOT NULL DEFAULT true,
    -- La secuencia del outbox de mto-configuration del ultimo evento aplicado: un evento anterior no
    -- cambia nada. Se compara dentro de la sentencia que escribe.
    source_sequence_number bigint,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT uq_work_element_source UNIQUE (type, source_entity_id)
);

-- La tira de una via: sus elementos en el orden fisico.
CREATE INDEX idx_work_element_track ON work_element (track_id, type, order_in_track, kp, id);
-- El avance por paquete: cuantos elementos de cada tipo.
CREATE INDEX idx_work_element_package ON work_element (execution_package_id, type) WHERE enabled;
-- Las mensulas de un perfil y los seccionadores de un poste: lo que el perfil propaga.
CREATE INDEX idx_work_element_parent ON work_element (parent_source_id) WHERE parent_source_id IS NOT NULL;

-- A que paquete pertenece cada via: lo dicen sus perfiles. Un canton, un seccionador sin poste y un
-- aislador solo saben su via, y el avance se agrupa por paquete.
CREATE VIEW track_execution_package AS
SELECT track_id, max(execution_package_id) AS execution_package_id
FROM work_element
WHERE type = 'PROFILE' AND enabled AND track_id IS NOT NULL AND execution_package_id IS NOT NULL
GROUP BY track_id;

-- ---------------------------------------------------------------------------------------------------
-- production_team
-- ---------------------------------------------------------------------------------------------------

CREATE TABLE production_team (
    -- El mismo uuid que en mto-resources: sin tabla de equivalencias.
    id uuid PRIMARY KEY,
    code varchar(32) NOT NULL,
    name varchar(150) NOT NULL,
    active boolean NOT NULL DEFAULT true,
    -- Los paquetes de ejecucion (ids de mto-configuration) en los que trabaja.
    execution_package_ids bigint[] NOT NULL DEFAULT '{}',
    -- {personId, code, fullName, username, category}; nulo si el equipo llega sin el.
    leader jsonb,
    supervisor jsonb,
    chief_supervisor jsonb,
    -- Los linemen, con la misma forma.
    members jsonb NOT NULL DEFAULT '[]',
    -- Los nombres de usuario, en minusculas, de todos los anteriores: el ambito de quien escribe.
    usernames varchar(100)[] NOT NULL DEFAULT '{}',
    default_vehicle_code varchar(32),
    source_sequence_number bigint,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_production_team_usernames ON production_team USING gin (usernames);

-- ---------------------------------------------------------------------------------------------------
-- work_activity
-- ---------------------------------------------------------------------------------------------------

-- Sobre que se mide una actividad.
CREATE TYPE work_scope AS ENUM ('PROFILE', 'CANTILEVER', 'WIRE_RUN', 'DISCONNECTOR', 'SECTION_INSULATOR');
-- A que perfiles aplica una actividad de perfil; las demas aplican a todo lo de su tipo.
CREATE TYPE work_applicability AS ENUM ('ALL', 'WITH_FOUNDATION', 'WITH_ANCHORAGE', 'WITH_PORTAL');

CREATE TABLE work_activity (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    -- Estable: no cambia nunca. La API nombra una actividad por su codigo.
    code varchar(40) NOT NULL,
    name varchar(150) NOT NULL,
    sort_order integer NOT NULL,
    scope work_scope NOT NULL,
    applicability work_applicability NOT NULL DEFAULT 'ALL',
    -- Su peso en el avance total.
    weight numeric(6, 2) NOT NULL DEFAULT 1,
    active boolean NOT NULL DEFAULT true,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by varchar(100) NOT NULL DEFAULT 'system',
    updated_by varchar(100) NOT NULL DEFAULT 'system',
    CONSTRAINT uq_work_activity_code UNIQUE (code),
    CONSTRAINT chk_work_activity_weight CHECK (weight >= 0),
    CONSTRAINT chk_work_activity_applicability CHECK (applicability = 'ALL' OR scope = 'PROFILE')
);

CREATE TABLE work_activity_aud (
    id uuid NOT NULL,
    rev integer NOT NULL,
    revtype smallint,
    code varchar(40),
    name varchar(150),
    sort_order integer,
    scope work_scope,
    applicability work_applicability,
    weight numeric(6, 2),
    active boolean,
    CONSTRAINT pk_work_activity_aud PRIMARY KEY (rev, id),
    CONSTRAINT fk_work_activity_aud_revision FOREIGN KEY (rev) REFERENCES audit_revision (id)
);

CREATE INDEX idx_work_activity_aud_id_rev ON work_activity_aud (id, rev);

-- El orden habitual de montaje de una catenaria. Es orientativo: registrar una actividad sin su
-- anterior avisa, no bloquea.
INSERT INTO work_activity (code, name, sort_order, scope, applicability, weight) VALUES
    ('SETTING_OUT',             'Replanteo',                              10, 'PROFILE',           'ALL',             1),
    ('FOUNDATION_EXCAVATION',   'Excavación de cimentación',              20, 'PROFILE',           'WITH_FOUNDATION', 3),
    ('FOUNDATION_CONCRETE',     'Hormigonado de macizo',                  30, 'PROFILE',           'WITH_FOUNDATION', 4),
    ('ANCHOR_FOUNDATION',       'Macizo de anclaje',                      40, 'PROFILE',           'WITH_ANCHORAGE',  3),
    ('POLE_ERECTION',           'Izado de poste',                         50, 'PROFILE',           'ALL',             4),
    ('PORTAL',                  'Pórtico',                                60, 'PROFILE',           'WITH_PORTAL',     4),
    ('POLE_DRESSING',           'Vestido de poste',                       70, 'PROFILE',           'ALL',             3),
    ('CANTILEVER_ASSEMBLY',     'Montaje de ménsulas',                    80, 'CANTILEVER',        'ALL',             4),
    ('FEEDER_STRINGING',        'Tendido de feeder y retorno',            90, 'WIRE_RUN',          'ALL',             3),
    ('MESSENGER_STRINGING',     'Tendido de sustentador',                100, 'WIRE_RUN',          'ALL',             5),
    ('CONTACT_WIRE_STRINGING',  'Tendido de hilo de contacto',           110, 'WIRE_RUN',          'ALL',             5),
    ('DROPPERS',                'Pendolado',                             120, 'WIRE_RUN',          'ALL',             4),
    ('ADJUSTMENT',              'Regulación y atirantado',               130, 'WIRE_RUN',          'ALL',             4),
    ('DISCONNECTORS',           'Seccionadores',                         140, 'DISCONNECTOR',      'ALL',             2),
    ('SECTION_INSULATORS',      'Aisladores de sección y agujas',        150, 'SECTION_INSULATOR', 'ALL',             2),
    ('EARTHING',                'Puesta a tierra y señalización',        160, 'PROFILE',           'ALL',             1),
    ('FINAL_CHECK',             'Verificación final',                    170, 'WIRE_RUN',          'ALL',             2);

-- ---------------------------------------------------------------------------------------------------
-- wire_run
-- ---------------------------------------------------------------------------------------------------

CREATE TABLE wire_run (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    -- El que le da la obra (C-01, 14A-T2-03...), unico en su via.
    code varchar(40) NOT NULL,
    track_id bigint NOT NULL,
    start_kp numeric(12, 3) NOT NULL,
    end_kp numeric(12, 3) NOT NULL,
    -- Sobre ella se miden el tendido, el pendolado y la regulacion. No siempre es end_kp - start_kp:
    -- el hilo no va en linea recta, y se puede corregir.
    length_m numeric(12, 3) NOT NULL,
    notes varchar(500),
    enabled boolean NOT NULL DEFAULT true,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by varchar(100) NOT NULL DEFAULT 'system',
    updated_by varchar(100) NOT NULL DEFAULT 'system',
    CONSTRAINT uq_wire_run_track_code UNIQUE (track_id, code),
    CONSTRAINT chk_wire_run_kp CHECK (end_kp >= start_kp),
    CONSTRAINT chk_wire_run_length CHECK (length_m > 0)
);

CREATE INDEX idx_wire_run_track ON wire_run (track_id, start_kp, id);

CREATE TABLE wire_run_aud (
    id uuid NOT NULL,
    rev integer NOT NULL,
    revtype smallint,
    code varchar(40),
    track_id bigint,
    start_kp numeric(12, 3),
    end_kp numeric(12, 3),
    length_m numeric(12, 3),
    notes varchar(500),
    enabled boolean,
    CONSTRAINT pk_wire_run_aud PRIMARY KEY (rev, id),
    CONSTRAINT fk_wire_run_aud_revision FOREIGN KEY (rev) REFERENCES audit_revision (id)
);

CREATE INDEX idx_wire_run_aud_id_rev ON wire_run_aud (id, rev);
