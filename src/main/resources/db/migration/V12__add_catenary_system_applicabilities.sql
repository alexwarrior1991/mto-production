-- Dos aplicabilidades nuevas, para que una obra con catenaria rigida no cuente postes donde hay soportes de
-- techo: CONVENTIONAL (un apoyo con poste y mensula) y RIGID (un soporte de catenaria rigida). Van en su propia
-- migracion porque PostgreSQL no deja usar un valor de enumerado en la transaccion que lo anade: V13 los usa.

ALTER TYPE work_applicability ADD VALUE IF NOT EXISTS 'CONVENTIONAL';
ALTER TYPE work_applicability ADD VALUE IF NOT EXISTS 'RIGID';
