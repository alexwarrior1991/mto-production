# Hoja de ruta

## Hecho

- **Fase 0, la base del servicio.** El proyecto con las piezas comunes de los hermanos (outbox, inbox,
  firma, seguridad, errores, paginación, merge-patch, auditoría), `V1`–`V3` (inbox, revisión de Envers,
  outbox), los dos consumidores con su topología (datos maestros de `mto-configuration`, equipos de
  `mto-resources`) sin manejadores todavía, el exchange propio, los permisos y su cadena, los ficheros de
  Keycloak, Docker, compose y CI.
- **Fase 1, datos de partida** (`V4`). `work_element` (perfiles, ménsulas, seccionadores, aisladores) y
  `production_team` con su dotación, alimentados por sus manejadores con la marca de secuencia dentro de la
  sentencia; el catálogo `work_activity` sembrado con sus actividades (17 entonces, 20 desde `V8`) y editable por su código; los
  cantones (`wire_run`) con su propuesta desde los anclajes de la vía. Lectura de elementos y equipos.
- **Fase 2, partes y avance** (`V5`). El parte diario con su dotación copiada del equipo, sus líneas de
  avance (una actividad sobre varios elementos, o metros sobre un cantón) y sus estados; las reglas que
  decide la base (un parte por equipo, fecha y turno; un elemento una vez por actividad; los metros de un
  cantón con su fila bloqueada); el ámbito por equipo (`ProductionScope`, 403 `SCP-403`); el avance
  calculado por actividad, vía y equipo, con la tira de una vía; los objetivos y lo previsto; y los eventos
  propios (`daily-report.*`, `milestone.reached`) con sus ejemplos.
- **Fase 3, web.** Las pantallas en `mto-frontend` y `mto-backoffice`, con las mismas rutas (`produccion/*`)
  y las mismas reglas: el panel de avance, la tira de una vía, los partes, los cantones, la planificación, los
  rendimientos y el catálogo de actividades.
- **Fase 4, material.** Las líneas de material de un parte (`material_usage`, `V6`) y su salida de
  `mto-stock` al enviarlo: idempotente por su línea, contra el proyecto `EP-<id>` del paquete, con la cuenta
  de servicio `mto-production-svc`. Un almacén que no contesta o dice que no deja la línea para reintentar
  (`POST .../materials/{lineId}/sync`) y nunca deshace el envío del parte.
- **Fase 5, avisos.** `mto-production` es fuente de `mto-notification` (la categoría `PRODUCTION`, su cola
  `mto.notification.production.queue` y `ProductionSourceAdapter`): un parte enviado avisa a
  `mto-production-manager`, uno rechazado al jefe de su equipo, y un hito alcanzado a `mto-production-manager`,
  con enlaces a `produccion/partes/{id}`, `produccion/vias/{trackId}` y `produccion`. Las dos aplicaciones
  enseñan la categoría «Producción» en el registro. `mto-configuration` y `mto-resources` anotan a este servicio
  entre sus consumidores.
- **El catálogo y los cantones, contrastados con la documentación de diseño** (`mto-ocs-documentation`: las
  instrucciones de montaje `PAC/IE/001`–`037` y el *System Description* del OCS). El catálogo gana las ménsulas
  en taller, los equipos de compensación (solo donde se ancla la catenaria, `WITH_TENSIONING`) y el repaso de
  ménsulas (`V7`, `V8`); «macizo de anclaje» aplica solo donde hay macizo; y la propuesta de cantones sabe qué
  anclajes delimitan uno, que dos consecutivos se solapan y que ninguno pasa de 1.400 m.

## Siguiente

- **El e2e de Playwright** (`mto-frontend/e2e/`, que recorre las dos aplicaciones): republicar los perfiles de una
  vía, crear un equipo de construcción en Recursos, registrar un parte con avance y material, enviarlo y
  aprobarlo, y ver el avance en el panel y en la tira. Espera a que la imagen de este servicio esté publicada:
  `mto-platform/scripts/e2e.sh` usa la publicada de cada hermano.
- **El perfil de puesto `mto-position-chief-construction`** en `mto-platform`, con su categoría en el informe
  de puestos y perfiles de `mto-resources`.

## Fuera, a propósito

Certificaciones económicas, programa de obra con dependencias, exportación a Excel/PDF, fotos del parte,
y que mantenimiento vea a los equipos de construcción como no disponibles.
