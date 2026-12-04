-- El parte diario de un equipo de construccion y el avance que registra (docs/03-database.md).
--
-- El avance NO se guarda: se calcula con una consulta agregada sobre progress_entry (docs/02-domain-model.md).
-- Lo que si decide la base, dentro de la sentencia que escribe:
--   * un parte por equipo, fecha y turno (uq_daily_report_team_date_shift);
--   * un elemento se hace una vez por actividad (uq_progress_entry_activity_element);
--   * un hito se cuenta una vez (pk de progress_milestone).

CREATE TYPE daily_report_status AS ENUM ('DRAFT', 'SUBMITTED', 'APPROVED');
CREATE TYPE work_shift AS ENUM ('DAY', 'NIGHT');

-- El codigo de un parte (PR-000001) sale de aqui, nunca de MAX + 1.
CREATE SEQUENCE daily_report_code_seq;

-- ---------------------------------------------------------------------------------------------------
-- daily_report
-- ---------------------------------------------------------------------------------------------------

CREATE TABLE daily_report (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    code varchar(16) NOT NULL,
    report_date date NOT NULL,
    shift work_shift NOT NULL,
    team_id uuid NOT NULL,
    -- El paquete de ejecucion (id de mto-configuration) en el que se trabajo: todo lo que registra el parte
    -- es de el.
    execution_package_id bigint NOT NULL,
    status daily_report_status NOT NULL DEFAULT 'DRAFT',
    notes text,
    -- Lo que paro o retraso el trabajo: lluvia, un corte de via que no se dio, una averia.
    incidents text,
    submitted_at timestamptz,
    submitted_by varchar(100),
    approved_at timestamptz,
    approved_by varchar(100),
    rejected_at timestamptz,
    rejected_by varchar(100),
    rejection_reason varchar(500),
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by varchar(100) NOT NULL DEFAULT 'system',
    updated_by varchar(100) NOT NULL DEFAULT 'system',
    CONSTRAINT uq_daily_report_code UNIQUE (code),
    CONSTRAINT uq_daily_report_team_date_shift UNIQUE (team_id, report_date, shift),
    CONSTRAINT fk_daily_report_team FOREIGN KEY (team_id) REFERENCES production_team (id)
);

-- La lista, en su orden por defecto, y sus filtros habituales.
CREATE INDEX idx_daily_report_date ON daily_report (report_date DESC, id);
CREATE INDEX idx_daily_report_package ON daily_report (execution_package_id, report_date DESC);
CREATE INDEX idx_daily_report_status ON daily_report (status, report_date DESC);

CREATE TABLE daily_report_aud (
    id uuid NOT NULL,
    rev integer NOT NULL,
    revtype smallint,
    code varchar(16),
    report_date date,
    shift work_shift,
    team_id uuid,
    execution_package_id bigint,
    status daily_report_status,
    notes text,
    incidents text,
    submitted_at timestamptz,
    submitted_by varchar(100),
    approved_at timestamptz,
    approved_by varchar(100),
    rejected_at timestamptz,
    rejected_by varchar(100),
    rejection_reason varchar(500),
    CONSTRAINT pk_daily_report_aud PRIMARY KEY (rev, id),
    CONSTRAINT fk_daily_report_aud_revision FOREIGN KEY (rev) REFERENCES audit_revision (id)
);

CREATE INDEX idx_daily_report_aud_id_rev ON daily_report_aud (id, rev);

-- ---------------------------------------------------------------------------------------------------
-- daily_report_person: quien trabajo ese dia
-- ---------------------------------------------------------------------------------------------------

-- Una copia de la dotacion del equipo al crear el parte, editable: cambiar el equipo manana no reescribe el
-- parte de hoy. La persona es la de mto-resources (su uuid), sin clave ajena.
CREATE TABLE daily_report_person (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    report_id uuid NOT NULL,
    person_id uuid NOT NULL,
    person_code varchar(32),
    full_name varchar(260),
    username varchar(100),
    -- LEADER, LINEMAN o REINFORCEMENT (alguien de otro equipo).
    role varchar(20) NOT NULL,
    hours numeric(4, 2) NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by varchar(100) NOT NULL DEFAULT 'system',
    updated_by varchar(100) NOT NULL DEFAULT 'system',
    CONSTRAINT uq_daily_report_person UNIQUE (report_id, person_id),
    CONSTRAINT fk_daily_report_person_report FOREIGN KEY (report_id) REFERENCES daily_report (id) ON DELETE CASCADE,
    CONSTRAINT chk_daily_report_person_hours CHECK (hours >= 0 AND hours <= 24)
);

CREATE TABLE daily_report_person_aud (
    id uuid NOT NULL,
    rev integer NOT NULL,
    revtype smallint,
    report_id uuid,
    person_id uuid,
    person_code varchar(32),
    full_name varchar(260),
    username varchar(100),
    role varchar(20),
    hours numeric(4, 2),
    CONSTRAINT pk_daily_report_person_aud PRIMARY KEY (rev, id),
    CONSTRAINT fk_daily_report_person_aud_revision FOREIGN KEY (rev) REFERENCES audit_revision (id)
);

CREATE INDEX idx_daily_report_person_aud_id_rev ON daily_report_person_aud (id, rev);
CREATE INDEX idx_daily_report_person_aud_report ON daily_report_person_aud (report_id);

-- ---------------------------------------------------------------------------------------------------
-- progress_entry: lo que se hizo
-- ---------------------------------------------------------------------------------------------------

CREATE TABLE progress_entry (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    report_id uuid NOT NULL,
    activity_id uuid NOT NULL,
    -- Sobre un elemento, en unidades, o sobre un canton, en metros: uno de los dos, nunca los dos.
    element_id uuid,
    wire_run_id uuid,
    -- 1 sobre un elemento; los metros de ese dia sobre un canton, que admite parciales.
    quantity numeric(12, 3) NOT NULL,
    notes varchar(500),
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by varchar(100) NOT NULL DEFAULT 'system',
    updated_by varchar(100) NOT NULL DEFAULT 'system',
    CONSTRAINT fk_progress_entry_report FOREIGN KEY (report_id) REFERENCES daily_report (id) ON DELETE CASCADE,
    CONSTRAINT fk_progress_entry_activity FOREIGN KEY (activity_id) REFERENCES work_activity (id),
    CONSTRAINT fk_progress_entry_element FOREIGN KEY (element_id) REFERENCES work_element (id),
    CONSTRAINT fk_progress_entry_wire_run FOREIGN KEY (wire_run_id) REFERENCES wire_run (id),
    CONSTRAINT chk_progress_entry_target CHECK ((element_id IS NULL) <> (wire_run_id IS NULL)),
    CONSTRAINT chk_progress_entry_quantity CHECK (quantity > 0)
);

-- Un elemento se hace UNA vez por actividad, en cualquier parte y en cualquier estado: dos equipos que
-- registran el mismo poste a la vez chocan aqui, y el segundo recibe un 409.
CREATE UNIQUE INDEX uq_progress_entry_activity_element ON progress_entry (activity_id, element_id) WHERE element_id IS NOT NULL;
-- Los metros ya registrados sobre un canton por actividad: la suma que no puede pasar de su longitud.
CREATE INDEX idx_progress_entry_activity_wire_run ON progress_entry (activity_id, wire_run_id) WHERE wire_run_id IS NOT NULL;
CREATE INDEX idx_progress_entry_report ON progress_entry (report_id);
-- Lo hecho sobre un elemento, sea cual sea la actividad: la tira de una via.
CREATE INDEX idx_progress_entry_element ON progress_entry (element_id) WHERE element_id IS NOT NULL;

CREATE TABLE progress_entry_aud (
    id uuid NOT NULL,
    rev integer NOT NULL,
    revtype smallint,
    report_id uuid,
    activity_id uuid,
    element_id uuid,
    wire_run_id uuid,
    quantity numeric(12, 3),
    notes varchar(500),
    CONSTRAINT pk_progress_entry_aud PRIMARY KEY (rev, id),
    CONSTRAINT fk_progress_entry_aud_revision FOREIGN KEY (rev) REFERENCES audit_revision (id)
);

CREATE INDEX idx_progress_entry_aud_id_rev ON progress_entry_aud (id, rev);
CREATE INDEX idx_progress_entry_aud_report ON progress_entry_aud (report_id);

-- ---------------------------------------------------------------------------------------------------
-- activity_target: lo previsto
-- ---------------------------------------------------------------------------------------------------

-- Cuando empieza y cuando acaba una actividad en un paquete. Lo previsto a una fecha es lineal entre las dos.
CREATE TABLE activity_target (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    execution_package_id bigint NOT NULL,
    activity_id uuid NOT NULL,
    planned_start date NOT NULL,
    planned_end date NOT NULL,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by varchar(100) NOT NULL DEFAULT 'system',
    updated_by varchar(100) NOT NULL DEFAULT 'system',
    CONSTRAINT uq_activity_target UNIQUE (execution_package_id, activity_id),
    CONSTRAINT fk_activity_target_activity FOREIGN KEY (activity_id) REFERENCES work_activity (id),
    CONSTRAINT chk_activity_target_dates CHECK (planned_end >= planned_start)
);

CREATE TABLE activity_target_aud (
    id uuid NOT NULL,
    rev integer NOT NULL,
    revtype smallint,
    execution_package_id bigint,
    activity_id uuid,
    planned_start date,
    planned_end date,
    CONSTRAINT pk_activity_target_aud PRIMARY KEY (rev, id),
    CONSTRAINT fk_activity_target_aud_revision FOREIGN KEY (rev) REFERENCES audit_revision (id)
);

CREATE INDEX idx_activity_target_aud_id_rev ON activity_target_aud (id, rev);

-- ---------------------------------------------------------------------------------------------------
-- progress_milestone: un hito se cuenta una vez
-- ---------------------------------------------------------------------------------------------------

-- Una actividad que llega al 100 % en una via (TRACK) o en un paquete (PACKAGE). La fila es lo que hace que
-- el evento milestone.reached se publique una sola vez: 'insert ... on conflict do nothing' y su recuento.
-- Solo SQL nativo; no se audita.
CREATE TABLE progress_milestone (
    scope varchar(10) NOT NULL,
    scope_id bigint NOT NULL,
    activity_id uuid NOT NULL,
    reached_at timestamptz NOT NULL DEFAULT now(),
    report_id uuid,
    CONSTRAINT pk_progress_milestone PRIMARY KEY (scope, scope_id, activity_id),
    CONSTRAINT fk_progress_milestone_activity FOREIGN KEY (activity_id) REFERENCES work_activity (id),
    CONSTRAINT chk_progress_milestone_scope CHECK (scope IN ('TRACK', 'PACKAGE'))
);
