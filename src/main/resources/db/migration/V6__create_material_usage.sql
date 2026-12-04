-- El material gastado en un parte diario (docs/03-database.md).
--
-- Una linea por material y almacen de mto-stock. Al enviar el parte, cada linea es una salida del almacen
-- contra el proyecto del paquete (EP-<id>), con una clave de idempotencia que es la propia linea: repetirla
-- no saca el material dos veces. Sin reservas: se apunta lo que se gasto, no lo que se va a gastar.

CREATE TYPE material_sync_status AS ENUM ('PENDING', 'SYNCED', 'FAILED', 'REJECTED');

CREATE TABLE material_usage (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    report_id uuid NOT NULL,
    -- Ids de mto-stock, sin clave ajena. El codigo, el nombre y la unidad son una copia de cuando se apunto,
    -- para que el parte se lea sin preguntar al almacen.
    material_id uuid NOT NULL,
    material_code varchar(64),
    material_name varchar(255),
    unit_of_measure varchar(32),
    warehouse_id uuid NOT NULL,
    quantity numeric(19, 6) NOT NULL,
    notes varchar(500),
    -- PENDING: aun no se ha pedido la salida. SYNCED: el almacen la hizo. FAILED: no contesto (reintentar tiene
    -- sentido). REJECTED: dijo que no, con su motivo.
    stock_status material_sync_status NOT NULL DEFAULT 'PENDING',
    -- El proyecto de mto-stock contra el que salio, resuelto en el primer intento y fijo desde entonces: el
    -- cuerpo de la salida tiene que ser el mismo en cada reintento.
    stock_project_id uuid,
    stock_error_code varchar(32),
    stock_error varchar(1000),
    synced_at timestamptz,
    version bigint NOT NULL DEFAULT 0,
    created_at timestamptz NOT NULL DEFAULT now(),
    updated_at timestamptz NOT NULL DEFAULT now(),
    created_by varchar(100) NOT NULL DEFAULT 'system',
    updated_by varchar(100) NOT NULL DEFAULT 'system',
    CONSTRAINT fk_material_usage_report FOREIGN KEY (report_id) REFERENCES daily_report (id) ON DELETE CASCADE,
    CONSTRAINT chk_material_usage_quantity CHECK (quantity > 0)
);

CREATE INDEX idx_material_usage_report ON material_usage (report_id);
-- Lo que queda por sacar del almacen.
CREATE INDEX idx_material_usage_unsynced ON material_usage (stock_status) WHERE stock_status <> 'SYNCED';

CREATE TABLE material_usage_aud (
    id uuid NOT NULL,
    rev integer NOT NULL,
    revtype smallint,
    report_id uuid,
    material_id uuid,
    material_code varchar(64),
    material_name varchar(255),
    unit_of_measure varchar(32),
    warehouse_id uuid,
    quantity numeric(19, 6),
    notes varchar(500),
    stock_status material_sync_status,
    stock_project_id uuid,
    stock_error_code varchar(32),
    stock_error varchar(1000),
    synced_at timestamptz,
    CONSTRAINT pk_material_usage_aud PRIMARY KEY (rev, id),
    CONSTRAINT fk_material_usage_aud_revision FOREIGN KEY (rev) REFERENCES audit_revision (id)
);

CREATE INDEX idx_material_usage_aud_id_rev ON material_usage_aud (id, rev);
CREATE INDEX idx_material_usage_aud_report ON material_usage_aud (report_id);
