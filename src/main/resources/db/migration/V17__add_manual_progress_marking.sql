-- El avance puesto a mano, sin parte diario: lo que ya estaba hecho en una linea antes de esta aplicacion.
-- Lo normal sigue siendo el parte.
--
-- Una linea de avance es de un parte o de una marca, uno de los dos. Es la misma tabla a proposito: el indice
-- unico de siempre (uq_progress_entry_activity_element) impide contar dos veces lo mismo, venga de donde venga, y
-- los metros de un canton se suman todos juntos.

CREATE TABLE progress_marking (
    id uuid PRIMARY KEY DEFAULT gen_random_uuid(),
    -- El paquete de ejecucion (id de mto-configuration) del que es todo lo marcado.
    execution_package_id bigint NOT NULL,
    -- Lo que de verdad se marco, no lo que se pidio: marcar solo rellena lo que falta.
    track_ids bigint[] NOT NULL DEFAULT '{}',
    activity_codes text[] NOT NULL DEFAULT '{}',
    marked_elements integer NOT NULL DEFAULT 0,
    marked_metres numeric(14, 3) NOT NULL DEFAULT 0,
    notes varchar(500),
    created_at timestamptz NOT NULL DEFAULT now(),
    created_by varchar(100) NOT NULL,
    -- Deshacer quita sus lineas y deja la marca: queda quien la puso y quien la quito.
    undone_at timestamptz,
    undone_by varchar(100),
    CONSTRAINT chk_progress_marking_undone CHECK ((undone_at IS NULL) = (undone_by IS NULL))
);

-- La lista de un paquete, lo mas reciente primero.
CREATE INDEX idx_progress_marking_package ON progress_marking (execution_package_id, created_at DESC, id);

ALTER TABLE progress_entry ALTER COLUMN report_id DROP NOT NULL;
ALTER TABLE progress_entry ADD COLUMN marking_id uuid;
ALTER TABLE progress_entry ADD CONSTRAINT fk_progress_entry_marking FOREIGN KEY (marking_id) REFERENCES progress_marking (id);
ALTER TABLE progress_entry ADD CONSTRAINT chk_progress_entry_origin CHECK ((report_id IS NULL) <> (marking_id IS NULL));

-- Las lineas de una marca, para deshacerla y para decir cuantas le quedan.
CREATE INDEX idx_progress_entry_marking ON progress_entry (marking_id) WHERE marking_id IS NOT NULL;

-- progress_entry_aud no cambia: lo puesto a mano se escribe con SQL nativo, que Envers no ve, y su rastro es su
-- marca (docs/07-auditing.md).
COMMENT ON COLUMN progress_milestone.report_id IS 'El parte que llego al hito; nulo si se llego con lo puesto a mano, que no se publica';
