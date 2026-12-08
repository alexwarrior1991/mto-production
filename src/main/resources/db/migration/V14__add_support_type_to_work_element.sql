-- El tipo de soporte de un perfil, tal como lo publica mto-configuration (OCR SUPPORT, FLEXIBLE, SINGLE CANTILEVER...).
-- `rigid` ya dice si es de catenaria rigida; el codigo distingue ademas el apoyo que NO lo es del que no dice nada
-- (un perfil sin tipo de soporte en medio de un tramo de rigida no lo parte): lo usa la propuesta de cantones.
-- Los perfiles ya cargados lo reciben al republicarse.
ALTER TABLE work_element ADD COLUMN support_type_code varchar(100);
