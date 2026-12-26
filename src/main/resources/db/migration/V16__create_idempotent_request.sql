-- Escrituras idempotentes de un parte: la cabecera Idempotency-Key de POST /daily-reports,
-- POST /daily-reports/{id}/entries y POST /daily-reports/{id}/materials.
--
-- Quien escribe desde la obra (mto-mobile, sin cobertura la mitad del tiempo) manda una escritura y puede
-- quedarse sin respuesta: no sabe si se aplico. Si reintenta sin mas, duplica los metros de un canton o
-- una linea de material. Con la misma clave, el reintento encuentra aqui la peticion anterior y recibe lo
-- que creo, tal como esta ahora, sin escribir nada.
--
-- La garantia es la clave primaria, no una comprobacion en codigo: la escritura reclama su clave con un
-- INSERT ... ON CONFLICT DO NOTHING al principio de su propia transaccion, y una segunda peticion
-- simultanea con la misma clave espera en el indice hasta que la primera termina. Si la primera confirmo,
-- la segunda no inserta nada y lee lo que se creo; si revirtio (el servicio dijo que no), la reclamacion
-- se fue con ella y la segunda se ejecuta como si fuera la primera.
--
-- Es el idempotent_request de mto-stock, mas simple. No se audita: se escribe solo con SQL nativo.

CREATE TABLE idempotent_request (
    -- CREATE_REPORT, ADD_ENTRIES o ADD_MATERIAL. Texto y no un enumerado: una operacion nueva no es una migracion.
    operation varchar(40) NOT NULL,
    -- De quien es la clave: el usuario del token. La misma clave de otra persona es otra peticion.
    created_by varchar(255) NOT NULL,
    -- La clave tal como llego en la cabecera: de 1 a 255 caracteres ASCII visibles.
    idempotency_key varchar(255) NOT NULL,
    -- SHA-256 de lo que pedia. La misma clave con otro cuerpo no es una peticion nueva sino un error del
    -- cliente: 409 IDEM-001, sin escribir nada.
    request_hash varchar(64) NOT NULL,
    -- Lo que creo: el parte, sus lineas de avance o su linea de material, por sus ids separados por comas.
    -- Sin clave ajena: lo creado puede borrarse despues, y entonces el reintento dice que ya no existe.
    -- Solo esta vacio dentro de la transaccion que lo escribe.
    resource_ids text,
    created_at timestamptz NOT NULL DEFAULT now(),
    CONSTRAINT pk_idempotent_request PRIMARY KEY (operation, created_by, idempotency_key)
);

-- La purga diaria borra por antiguedad.
CREATE INDEX idx_idempotent_request_created_at ON idempotent_request (created_at);
