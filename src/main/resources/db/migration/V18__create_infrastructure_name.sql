-- Los nombres de los paquetes y las vias de mto-configuration. Aqui solo habia ids, y el panel impreso con «8» en vez
-- de «EP6» no lo lee nadie: el id de un paquete no tiene que ver con su nombre.
--
-- Es una foto de solo lectura de sus dos eventos (execution-package y track), que ya llegaban a la cola y se ignoraban:
-- los de lo que ya existe llegan al republicarlo. La escribe solo InfrastructureNameRepository, con la marca de agua
-- dentro de la sentencia, como las demas fotos. No es una entidad: no se modifica por la API ni se audita. Un borrado no
-- la toca: el nombre de lo que ya no esta sigue haciendo falta para lo que se hizo sobre ello.
CREATE TABLE infrastructure_name (
    kind                   varchar(30)  NOT NULL,
    source_id              bigint       NOT NULL,
    name                   varchar(255) NOT NULL,
    source_sequence_number bigint,
    updated_at             timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT pk_infrastructure_name PRIMARY KEY (kind, source_id),
    CONSTRAINT chk_infrastructure_name_kind CHECK (kind IN ('EXECUTION_PACKAGE', 'TRACK'))
);
