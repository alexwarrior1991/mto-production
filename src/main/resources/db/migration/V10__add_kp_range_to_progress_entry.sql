-- Entre que KP se tendio lo de una linea de avance sobre un canton. Opcional: una linea de antes, o una que no lo
-- dice, sigue valiendo por sus metros. Con ello el mapa de produccion sabe que vanos estan tendidos, y no solo
-- cuantos metros lleva el canton.

ALTER TABLE progress_entry ADD COLUMN from_kp numeric(12, 3);
ALTER TABLE progress_entry ADD COLUMN to_kp numeric(12, 3);

ALTER TABLE progress_entry ADD CONSTRAINT chk_progress_entry_kp_range CHECK (
    (from_kp IS NULL AND to_kp IS NULL)
    OR (from_kp IS NOT NULL AND to_kp IS NOT NULL AND from_kp <> to_kp AND wire_run_id IS NOT NULL)
);

ALTER TABLE progress_entry_aud ADD COLUMN from_kp numeric(12, 3);
ALTER TABLE progress_entry_aud ADD COLUMN to_kp numeric(12, 3);
