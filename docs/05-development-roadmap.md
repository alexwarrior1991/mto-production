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
  (`POST .../materials/{lineId}/sync`) y nunca deshace el envío del parte. Después: el envío no espera al
  almacén más de 10 s, lo que no salió se reintenta solo cada 5 minutos, y las llamadas pasan por el circuito
  `stock`.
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
- **Fase 6, el cierre.** El perfil de puesto `mto-position-chief-construction` en `mto-platform` (los cuatro
  permisos de producción, el personal y la flota, y la lectura de infraestructura y almacén; usuario de
  desarrollo `construccion.jefe`): `mto-resources` lo espera de la categoría `CHIEF_CONSTRUCTION` en su informe de
  puestos y perfiles, y `mto-notification` le avisa de lo mismo que a `mto-production-manager`. Y el e2e de
  Playwright (`mto-frontend/e2e/production.spec.js`): una vía con sus perfiles y un equipo de construcción que
  llegan por evento, el cantón propuesto y dado de alta, un parte con avance y material enviado y aprobado, la
  salida en `mto-stock`, y el avance en el panel y en la tira de las dos aplicaciones.
- **El mapa de producción.** `GET /tracks/{trackId}/map` da una vía ya dibujable: sus postes por fases
  (cimentación, poste, ménsulas), sus vanos con el tendido del cantón que los cubre, sus seccionadores y
  aisladores y sus cantones con su carril. Cada actividad es de una fase (`stage`, `V9`). Las dos aplicaciones lo
  pintan en `produccion/mapa`.
- **Entre qué KP se tendió.** Una línea de un cantón puede decir su tramo (`fromKp`, `toKp`, `V10`), y el mapa
  pinta cada vano con lo que de verdad tiene tendido.
- **Equipos y partes con vehículos.** Un equipo trae sus vehículos (`vehicles`) y la flota llega por
  `mto.resources.vehicle.*` (`fleet_vehicle`, `V15`); un parte nace con los del equipo y se ajustan con
  `PUT /daily-reports/{id}/vehicles`, y sus eventos los cuentan. Las pantallas de las dos aplicaciones, por hacer.
- **Avance puesto a mano** (`V17`). Lo que ya estaba hecho en una línea antes de la aplicación se marca sin parte
  diario, al 100 % por actividad o elemento a elemento, y se puede deshacer (`/progress/markings`); los cantones de
  una vía que no tiene ninguno se dan de alta de una vez desde su propuesta (`POST /wire-runs/proposals`). La
  pantalla, «Marcar avance», en las dos aplicaciones.
- **El panel de producción** (`V18`). Cómo avanza la obra, un paquete o una vía en un periodo, frente a lo previsto: su
  curva, su ritmo, sus fases, sus vías, sus actividades, sus partes y sus equipos (`GET /progress/dashboard`), en
  pantalla en las dos aplicaciones («Panel») y en Excel y PDF.

## Siguiente

Nada planificado. El e2e de producción corre en el CI de `mto-frontend`, `mto-backoffice` y `mto-platform`.

## Fuera, a propósito

Certificaciones económicas, programa de obra con dependencias, fotos del parte,
y que mantenimiento vea a los equipos de construcción como no disponibles.
