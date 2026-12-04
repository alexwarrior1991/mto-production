-- El catalogo de actividades, contrastado con las instrucciones de ejecucion del montaje de catenaria
-- (PAC/IE/001 a 037) y con el diseno del OCS (docs/02-domain-model.md, Actividad):
--
--   * Las mensulas se construyen en taller (PAC/IE/007 y 008) antes de montarse en el poste (009), y se
--     repasan una a una cuando la catenaria ya esta tendida y pendolada (036). Son tres actividades, no una.
--   * Los equipos de compensacion (PAC/IE/006) se montan en los perfiles donde se ancla la catenaria, antes de
--     tender los conductores.
--   * La verificacion final es el «repaso y puesta a punto de la catenaria» (PAC/IE/037).
--
-- El nombre solo se cambia donde sigue siendo el sembrado: uno que alguien ya cambio se respeta.

INSERT INTO work_activity (code, name, sort_order, scope, applicability, weight) VALUES
    ('CANTILEVER_PREASSEMBLY', 'Construcción de ménsulas en taller',   75, 'CANTILEVER', 'ALL',             2),
    ('TENSIONING_DEVICES',     'Equipos de compensación',              85, 'PROFILE',    'WITH_TENSIONING', 3),
    ('CANTILEVER_ADJUSTMENT',  'Repaso y puesta a punto de ménsulas', 125, 'CANTILEVER', 'ALL',             2);

UPDATE work_activity SET name = 'Montaje de ménsulas en el poste' WHERE code = 'CANTILEVER_ASSEMBLY' AND name = 'Montaje de ménsulas';
UPDATE work_activity SET name = 'Repaso y puesta a punto de la catenaria' WHERE code = 'FINAL_CHECK' AND name = 'Verificación final';
