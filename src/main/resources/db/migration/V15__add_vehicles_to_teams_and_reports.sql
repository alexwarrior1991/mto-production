-- Los equipos de construccion y los partes diarios se componen de personas Y de vehiculos de mto-resources.
--
--   * production_team.vehicles: los vehiculos del equipo, tal como los trae su evento.
--   * fleet_vehicle: la foto minima de la flota (mto.resources.vehicle.*), para saber que vehiculo existe y
--     esta activo cuando un parte lo nombra.
--   * daily_report_vehicle: con que vehiculos se trabajo ese dia, una copia como la de las personas.

-- ---------------------------------------------------------------------------------------------------
-- production_team.vehicles
-- ---------------------------------------------------------------------------------------------------

-- [{id, code, main}], ordenados por codigo como llegan. Los equipos ya guardados se quedan sin ninguno hasta
-- su siguiente evento (o un republicado de mto-resources): de ellos solo se sabia el codigo del principal.
ALTER TABLE production_team ADD COLUMN vehicles jsonb NOT NULL DEFAULT '[]';

-- ---------------------------------------------------------------------------------------------------
-- fleet_vehicle
-- ---------------------------------------------------------------------------------------------------

CREATE TABLE fleet_vehicle (
    -- El mismo uuid que en mto-resources.
    id uuid PRIMARY KEY,
    code varchar(32) NOT NULL,
    name varchar(150),
    type_code varchar(32),
    type_name varchar(150),
    -- Valores de mto-resources (RAIL_ONLY, ROAD_RAIL, ROAD_ONLY, OPERATIONAL...): texto, no enumerados de aqui.
    mobility varchar(32),
    active boolean NOT NULL DEFAULT true,
    available boolean,
    operational_status varchar(32),
    source_sequence_number bigint,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now()
);

CREATE INDEX idx_fleet_vehicle_code ON fleet_vehicle (code);

-- ---------------------------------------------------------------------------------------------------
-- daily_report_vehicle: con que se trabajo ese dia
-- ---------------------------------------------------------------------------------------------------

-- Una copia de los vehiculos del equipo al crear el parte, editable: cambiar el equipo manana no reescribe el
-- parte de hoy. El vehiculo es el de mto-resources (su uuid), sin clave ajena.
CREATE TABLE daily_report_vehicle (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    report_id uuid NOT NULL,
    vehicle_id uuid NOT NULL,
    vehicle_code varchar(32),
    vehicle_name varchar(150),
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by varchar(100) NOT NULL DEFAULT 'system',
    updated_by varchar(100) NOT NULL DEFAULT 'system',
    CONSTRAINT uq_daily_report_vehicle UNIQUE (report_id, vehicle_id),
    CONSTRAINT fk_daily_report_vehicle_report FOREIGN KEY (report_id) REFERENCES daily_report (id) ON DELETE CASCADE
);

CREATE TABLE daily_report_vehicle_aud (
    id uuid NOT NULL,
    rev integer NOT NULL,
    revtype smallint,
    report_id uuid,
    vehicle_id uuid,
    vehicle_code varchar(32),
    vehicle_name varchar(150),
    CONSTRAINT pk_daily_report_vehicle_aud PRIMARY KEY (rev, id),
    CONSTRAINT fk_daily_report_vehicle_aud_revision FOREIGN KEY (rev) REFERENCES audit_revision (id)
);

CREATE INDEX idx_daily_report_vehicle_aud_id_rev ON daily_report_vehicle_aud (id, rev);
CREATE INDEX idx_daily_report_vehicle_aud_report ON daily_report_vehicle_aud (report_id);
