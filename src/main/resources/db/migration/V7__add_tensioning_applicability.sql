-- Una aplicabilidad mas para las actividades de perfil: WITH_TENSIONING, los perfiles donde se ancla la catenaria
-- (sustentador e hilo de contacto), que son los que llevan equipo de compensacion o punto fijo. ALTER TYPE ...
-- ADD VALUE corre dentro de la transaccion de Flyway; la unica condicion es no usar el valor nuevo en esta misma
-- migracion, y por eso las actividades que lo usan nacen en V8.
ALTER TYPE work_applicability ADD VALUE IF NOT EXISTS 'WITH_TENSIONING';
