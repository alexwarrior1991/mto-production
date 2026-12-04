# Hoja de ruta

## Hecho

- **Fase 0, la base del servicio.** El proyecto con las piezas comunes de los hermanos (outbox, inbox,
  firma, seguridad, errores, paginación, merge-patch, auditoría), `V1`–`V3` (inbox, revisión de Envers,
  outbox), los dos consumidores con su topología (datos maestros de `mto-configuration`, equipos de
  `mto-resources`) sin manejadores todavía, el exchange propio, los permisos y su cadena, los ficheros de
  Keycloak, Docker, compose y CI.
- **Fase 1, datos de partida** (`V4`). `work_element` (perfiles, ménsulas, seccionadores, aisladores) y
  `production_team` con su dotación, alimentados por sus manejadores con la marca de secuencia dentro de la
  sentencia; el catálogo `work_activity` sembrado con las 17 actividades y editable por su código; los
  cantones (`wire_run`) con su propuesta desde los anclajes de la vía. Lectura de elementos y equipos.

## Siguiente

- **Revisar el catálogo y la propuesta de cantones con la documentación de diseño de la catenaria** (OCS
  preliminary design, procedimientos de montaje), cuando esté accesible: qué códigos de anclaje delimitan un
  cantón y si falta o sobra alguna actividad.
- **Fase 2, partes y avance.** El ámbito por equipo (`ProductionScope`) y el parte diario con sus personas y sus líneas de avance, sus estados, las
  reglas que decide la base (una vez por actividad, los metros de un cantón), las consultas de avance por
  actividad, vía y equipo, los objetivos y los eventos propios con sus ejemplos.
- **Fase 3, web.** Las pantallas en `mto-frontend` y `mto-backoffice`, con las mismas rutas
  (`produccion/*`) y las mismas reglas.
- **Fase 4, material.** Las líneas de material del parte y su salida idempotente en `mto-stock`.
- **Fase 5, avisos.** `mto-production` como fuente de `mto-notification`, y el e2e.

## Fuera, a propósito

Certificaciones económicas, programa de obra con dependencias, exportación a Excel/PDF, fotos del parte,
y que mantenimiento vea a los equipos de construcción como no disponibles.
