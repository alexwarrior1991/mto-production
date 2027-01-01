# Base de datos

PostgreSQL, base `mto_production`. Flyway corre al arrancar sobre `src/main/resources/db/migration` y
Hibernate es `ddl-auto: validate` en todos los perfiles: un cambio de esquema es siempre una migración
nueva, y una que cambia una tabla auditada cambia su gemela `_aud` en la misma migración.

## Migraciones

| Migración | Qué crea |
|---|---|
| `V1__create_inbox_message_table` | El inbox de lo que se consume, único por `(message_id, source_service)` |
| `V2__create_audit_revision` | La revisión de Envers (`audit_revision`), con origen, usuario y correlación |
| `V3__create_outbox_message_table` | El outbox de los eventos propios |
| `V4__create_starting_data` | `work_element`, la vista `track_execution_package`, `production_team`, `work_activity` (con sus 17 filas) y `wire_run`, con las gemelas `_aud` de las dos últimas |
| `V5__create_daily_reports_and_progress` | `daily_report` (y su secuencia de códigos), `daily_report_person`, `progress_entry`, `activity_target`, sus gemelas `_aud`, y `progress_milestone` |
| `V6__create_material_usage` | `material_usage` y su gemela `_aud`: el material gastado en un parte y cómo fue su salida del almacén |
| `V7__add_tensioning_applicability` | El valor `WITH_TENSIONING` de `work_applicability` |
| `V8__align_activities_with_assembly_procedures` | Tres actividades (ménsulas en taller, equipos de compensación, repaso de ménsulas) y dos nombres, como las instrucciones de montaje |
| `V9__add_stage_to_work_activity` | El tipo `work_stage` y la columna `stage` de `work_activity` (y de su gemela `_aud`), con el `CHECK` que la liga a su `scope` |
| `V10__add_kp_range_to_progress_entry` | `from_kp` y `to_kp` de `progress_entry` (y de su gemela `_aud`): entre qué KP se tendió una línea de un cantón, los dos o ninguno |
| `V11__create_track_station` | `track_station (track_id, station_id)`: todas las estaciones por las que pasa cada vía, que escribe el manejador de perfiles con `track.stationIds`; antes solo se guardaba la primera. Sin auditar ni entidad: SQL nativo |
| `V12__add_catenary_system_applicabilities` | `CONVENTIONAL` y `RIGID` en `work_applicability`. En su propia migración: PostgreSQL no deja usar un valor de enumerado en la transacción que lo añade |
| `V13__add_catenary_systems` | El enumerado `wire_system` y `wire_run.system` (por defecto `FLEXIBLE`; también en `_aud`); `work_element.rigid`; `work_activity.wire_systems` (y `_aud`), con su `CHECK` (lo lleva una actividad de cantón, y solo ella); el izado y el vestido de poste y las actividades de ménsula pasan a `CONVENTIONAL`; y cinco actividades nuevas: `RIGID_SUPPORT`, `RIGID_BAR_ASSEMBLY`, `RIGID_CONTACT_WIRE`, `FEEDER_CABLE` y `RETURN_CABLE` |
| `V15__add_vehicles_to_teams_and_reports` | `production_team.vehicles` (`jsonb`, `[{id, code, main}]`; los equipos ya guardados, sin ninguno hasta su siguiente evento); `fleet_vehicle`, la foto mínima de la flota de `mto-resources`; y `daily_report_vehicle` con su gemela `_aud` y sus índices |
| `V14__add_support_type_to_work_element` | `work_element.support_type_code`: el tipo de soporte del perfil tal como llega; lo usa la propuesta de cantones para no partir un tramo de rígida en un perfil que no dice el suyo |
| `V16__create_idempotent_request` | `idempotent_request`: las claves de la cabecera `Idempotency-Key` de crear un parte, registrar avance y apuntar material, únicas por `(operation, created_by, idempotency_key)`, con la huella de lo que pedían y los ids de lo que crearon |
| `V17__add_manual_progress_marking` | `progress_marking`, el avance puesto a mano; `progress_entry.report_id` admite nulo y `progress_entry.marking_id` dice de qué marca es, uno de los dos (`chk_progress_entry_origin`). `progress_entry_aud` no cambia: esas líneas las escribe SQL nativo, que Envers no ve |
| `V18__create_infrastructure_name` | `infrastructure_name`: los nombres de los paquetes y las vías de `mto-configuration`, para el panel y sus informes. Los de lo que ya existe llegan al republicarlos |

## Tablas

| Tabla | Qué guarda | Quién la escribe | Auditada |
|---|---|---|---|
| `work_element` | Un perfil, una ménsula, un seccionador o un aislador de `mto-configuration`. Único `(type, source_entity_id)` | Los manejadores de datos maestros, SQL nativo con `source_sequence_number` | no |
| `production_team` | Un equipo de construcción de `mto-resources`, con su mismo id. Sus personas y sus vehículos en `jsonb`, sus paquetes en `bigint[]` y `usernames` (índice GIN) para el ámbito | El manejador de sus eventos, SQL nativo con su marca | no |
| `work_activity` | El catálogo de actividades. `code` único e inmutable | La API (`PATCH` por código) | sí |
| `wire_run` | Un cantón. Único `(track_id, code)`; `end_kp >= start_kp`, `length_m > 0` | La API | sí |
| `daily_report` | Un parte: equipo, fecha, turno, paquete, estado. Único `(team_id, report_date, shift)`; código `PR-000001` de `daily_report_code_seq` | La API | sí |
| `daily_report_person` | Quién trabajó y cuántas horas, copiado del equipo. Único `(report_id, person_id)` | La API | sí |
| `daily_report_vehicle` | Con qué vehículos se trabajó: su id de `mto-resources`, su código y su nombre de ese día, copiados del equipo. Único `(report_id, vehicle_id)` | La API | sí |
| `fleet_vehicle` | Un vehículo de `mto-resources`, con su mismo id: código, nombre, modelo, movilidad, activo, disponible y estado (texto, no enumerados de aquí) | El manejador de sus eventos, SQL nativo con su marca | no |
| `progress_entry` | Una línea: actividad + elemento **o** cantón + cantidad. `CHECK` de que es uno de los dos. De un parte **o** de una marca a mano, otro `CHECK` | La API; las puestas a mano, `ProgressMarkingRepository` con SQL nativo | sí, salvo las puestas a mano |
| `progress_marking` | Una marca a mano: paquete, vías y actividades en las que marcó algo, cuánto, nota, quién y cuándo, y quién y cuándo la deshizo | `ProgressMarkingRepository`, SQL nativo | no: ella es el rastro |
| `material_usage` | El material gastado en un parte: ids de `mto-stock` (material, almacén, proyecto) sin clave ajena, una copia del código, el nombre y la unidad, la cantidad (`numeric(19,6)`) y `stock_status` | La API y el resultado de cada salida | sí |
| `activity_target` | Inicio y fin previstos de una actividad en un paquete. Único `(execution_package_id, activity_id)` | La API | sí |
| `progress_milestone` | Un hito alcanzado. Su clave `(scope, scope_id, activity_id)` es lo que hace que se publique una vez. Sin `report_id`, se llegó con lo puesto a mano: no se publicó, y se olvida al quitarlo | SQL nativo, `on conflict do nothing` | no |

Enumerados de PostgreSQL: `work_element_type`, `work_scope`, `work_applicability`, `daily_report_status`,
`work_shift`, `material_sync_status`.

Lo que decide la base sobre el avance:

- `uq_progress_entry_activity_element`, único parcial `(activity_id, element_id) where element_id is not
  null`: un elemento se hace una vez por actividad. Dos equipos que registran el mismo poste a la vez chocan
  aquí.
- Los metros sobre un cantón se suman con la fila del cantón bloqueada (`findByIdForUpdate`), con el índice
  `(activity_id, wire_run_id)`.
- Toda escritura sobre un parte empieza por su fila bloqueada.

Índices de `work_element`: `(track_id, type, order_in_track, kp, id)` para la tira de una vía,
`(execution_package_id, type) where enabled` para el avance por paquete y `(parent_source_id)` para lo que
un perfil propaga.
| `infrastructure_name` | El nombre de un paquete o de una vía. Única `(kind, source_id)`: el paquete 5 y la vía 5 existen a la vez. Un borrado no la toca | Los manejadores de `execution-package` y `track`, SQL nativo con la marca de secuencia | no |
| `idempotent_request` | Una fila por escritura con `Idempotency-Key`: la operación, de quién es la clave, la huella de lo pedido y los ids de lo creado. Se olvida a los 30 días (`app.idempotency.retention`) | `IdempotentRequests`, SQL nativo con `on conflict do nothing`, dentro de la transacción de la escritura | No |


## Identificadores

| Qué | Tipo | Por qué |
|---|---|---|
| Filas propias | `uuid` (`gen_random_uuid()`) | Como los hermanos; nunca se enseña en pantalla |
| Lo que ve la persona | código de secuencia (`PR-000001`) o código propio | Nunca `MAX + 1` |
| Vía, EP, estación de `mto-configuration` | `bigint` sin clave ajena | Allí son `Long` |
| `work_element` | `uuid` propio + único `(type, source_entity_id)` | El id de `mto-configuration` se repite entre perfil, ménsula, seccionador y aislador |
| Equipos, personas y vehículos de `mto-resources` | su mismo `uuid` como clave primaria | El mismo id en los dos lados |
| Material, almacén, proyecto de `mto-stock` | `uuid` sin clave ajena | Allí son UUID |

## Reglas que decide la base

La idempotencia y el orden se deciden dentro de la sentencia que escribe, nunca leyendo y escribiendo
después: `insert ... on conflict`, `update ... where` con su recuento de filas, índices únicos parciales.
