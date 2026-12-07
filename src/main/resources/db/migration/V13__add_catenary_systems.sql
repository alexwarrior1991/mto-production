-- La obra no es siempre catenaria flexible ferroviaria: el metro (Linha Rubi de Metro do Porto) es en gran parte
-- catenaria rigida en tunel y catenaria tranviaria en superficie, y sus feeders y su cable de retorno no siguen
-- los cantones. Hasta ahora toda actividad de tendido aplicaba a todo canton y toda actividad de poste a todo
-- perfil, asi que un tramo de rigida habria tenido siempre pendientes el sustentador y el pendolado.
--
-- Tres piezas:
--   1. Cada tramo de tendido (wire_run) dice su sistema: lo que se tiende en el.
--   2. Cada actividad de tendido dice a que sistemas aplica (wire_systems); las que ya habia siguen aplicando a
--      la flexible, que es lo que eran todos los cantones dados de alta.
--   3. Cada apoyo dice si es un soporte de catenaria rigida (work_element.rigid, del tipo de soporte que publica
--      mto-configuration): los postes y las mensulas dejan de aplicarle, y le aplica su propio montaje.

CREATE TYPE wire_system AS ENUM ('FLEXIBLE', 'TRAMWAY', 'RIGID', 'FEEDER', 'RETURN');

ALTER TABLE wire_run ADD COLUMN system wire_system NOT NULL DEFAULT 'FLEXIBLE';
ALTER TABLE wire_run_aud ADD COLUMN system wire_system;

-- Lo ya cargado no se sabe (el tipo de soporte no se guardaba): llega con el siguiente evento de cada perfil, o
-- republicando los perfiles en mto-configuration.
ALTER TABLE work_element ADD COLUMN rigid boolean NOT NULL DEFAULT false;

ALTER TABLE work_activity ADD COLUMN wire_systems varchar(100);
ALTER TABLE work_activity_aud ADD COLUMN wire_systems varchar(100);

UPDATE work_activity SET wire_systems = CASE code
        WHEN 'FEEDER_STRINGING' THEN 'FLEXIBLE'
        WHEN 'MESSENGER_STRINGING' THEN 'FLEXIBLE'
        WHEN 'DROPPERS' THEN 'FLEXIBLE'
        WHEN 'CONTACT_WIRE_STRINGING' THEN 'FLEXIBLE,TRAMWAY'
        WHEN 'ADJUSTMENT' THEN 'FLEXIBLE,TRAMWAY,RIGID'
        WHEN 'FINAL_CHECK' THEN 'FLEXIBLE,TRAMWAY,RIGID'
        ELSE 'FLEXIBLE'
    END
 WHERE scope = 'WIRE_RUN';

ALTER TABLE work_activity ADD CONSTRAINT chk_work_activity_wire_systems CHECK (
    (scope = 'WIRE_RUN') = (wire_systems IS NOT NULL)
);

-- Hasta ahora solo una actividad de perfil podia no aplicar a todo lo suyo; ahora tampoco una de mensula aplica a
-- la de un soporte de rigida.
ALTER TABLE work_activity DROP CONSTRAINT chk_work_activity_applicability;
ALTER TABLE work_activity ADD CONSTRAINT chk_work_activity_applicability CHECK (
    applicability = 'ALL' OR scope = 'PROFILE' OR (scope = 'CANTILEVER' AND applicability = 'CONVENTIONAL')
);

-- Un poste se iza y se viste, y una mensula se monta, donde hay poste: no en un soporte de catenaria rigida.
UPDATE work_activity SET applicability = 'CONVENTIONAL'
 WHERE code IN ('POLE_ERECTION', 'POLE_DRESSING', 'CANTILEVER_PREASSEMBLY', 'CANTILEVER_ASSEMBLY', 'CANTILEVER_ADJUSTMENT')
   AND applicability = 'ALL';

-- Lo basico de lo que faltaba (MQT de la Linha Rubi, tomo 11): el soporte y las barras de la rigida con su hilo,
-- y el feeder y el retorno como tramos propios. Nada de cables menores ni de protecciones.
INSERT INTO work_activity (code, name, sort_order, scope, applicability, weight, stage, wire_systems) VALUES
    ('RIGID_SUPPORT',      'Montaje de soportes de catenaria rígida',               52, 'PROFILE',  'RIGID', 4, 'POLE',   NULL),
    ('FEEDER_CABLE',       'Tendido de cable de feeder',                            92, 'WIRE_RUN', 'ALL',   3, 'WIRING', 'FEEDER'),
    ('RETURN_CABLE',       'Tendido de cable de retorno',                           94, 'WIRE_RUN', 'ALL',   3, 'WIRING', 'RETURN'),
    ('RIGID_BAR_ASSEMBLY', 'Montaje de barras de carril conductor',                102, 'WIRE_RUN', 'ALL',   5, 'WIRING', 'RIGID'),
    ('RIGID_CONTACT_WIRE', 'Colocación de hilo de contacto en el carril conductor', 112, 'WIRE_RUN', 'ALL',   4, 'WIRING', 'RIGID')
ON CONFLICT (code) DO NOTHING;
