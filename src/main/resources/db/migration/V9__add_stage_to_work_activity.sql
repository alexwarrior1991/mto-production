-- La fase de la obra a la que pertenece una actividad: lo que el mapa de produccion pinta de un poste
-- (su cimentacion, el poste, sus mensulas), de un canton (el tendido) y de un seccionador o un aislador (el
-- equipo). Como el scope y la aplicabilidad, no cambia nunca: lo ya dibujado se lee con ella.
--
-- Va ligada a sobre que se mide: una actividad de perfil es de cimentacion o de poste, una de mensula es de
-- mensulas, una de canton es de tendido y una de seccionador o de aislador, de equipos.

CREATE TYPE work_stage AS ENUM ('FOUNDATION', 'POLE', 'CANTILEVER', 'WIRING', 'EQUIPMENT');

ALTER TABLE work_activity ADD COLUMN stage work_stage;

UPDATE work_activity SET stage = (CASE
        WHEN scope = 'WIRE_RUN' THEN 'WIRING'
        WHEN scope = 'CANTILEVER' THEN 'CANTILEVER'
        WHEN scope IN ('DISCONNECTOR', 'SECTION_INSULATOR') THEN 'EQUIPMENT'
        -- De perfil: el replanteo y los macizos son la cimentacion; lo demas, el poste.
        WHEN code = 'SETTING_OUT' OR applicability IN ('WITH_FOUNDATION', 'WITH_ANCHORAGE') THEN 'FOUNDATION'
        ELSE 'POLE'
    END)::work_stage;

ALTER TABLE work_activity ALTER COLUMN stage SET NOT NULL;

ALTER TABLE work_activity ADD CONSTRAINT chk_work_activity_stage CHECK (
    (scope = 'WIRE_RUN' AND stage = 'WIRING')
    OR (scope = 'CANTILEVER' AND stage = 'CANTILEVER')
    OR (scope IN ('DISCONNECTOR', 'SECTION_INSULATOR') AND stage = 'EQUIPMENT')
    OR (scope = 'PROFILE' AND stage IN ('FOUNDATION', 'POLE'))
);

ALTER TABLE work_activity_aud ADD COLUMN stage work_stage;
