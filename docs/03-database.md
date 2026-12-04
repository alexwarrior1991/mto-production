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

## Tablas

| Tabla | Qué guarda | Quién la escribe | Auditada |
|---|---|---|---|
| `work_element` | Un perfil, una ménsula, un seccionador o un aislador de `mto-configuration`. Único `(type, source_entity_id)` | Los manejadores de datos maestros, SQL nativo con `source_sequence_number` | no |
| `production_team` | Un equipo de construcción de `mto-resources`, con su mismo id. Sus personas en `jsonb`, sus paquetes en `bigint[]` y `usernames` (índice GIN) para el ámbito | El manejador de sus eventos, SQL nativo con su marca | no |
| `work_activity` | El catálogo de actividades. `code` único e inmutable | La API (`PATCH` por código) | sí |
| `wire_run` | Un cantón. Único `(track_id, code)`; `end_kp >= start_kp`, `length_m > 0` | La API | sí |

Enumerados de PostgreSQL: `work_element_type`, `work_scope`, `work_applicability`.

Índices de `work_element`: `(track_id, type, order_in_track, kp, id)` para la tira de una vía,
`(execution_package_id, type) where enabled` para el avance por paquete y `(parent_source_id)` para lo que
un perfil propaga.

## Identificadores

| Qué | Tipo | Por qué |
|---|---|---|
| Filas propias | `uuid` (`gen_random_uuid()`) | Como los hermanos; nunca se enseña en pantalla |
| Lo que ve la persona | código de secuencia (`PR-000001`) o código propio | Nunca `MAX + 1` |
| Vía, EP, estación de `mto-configuration` | `bigint` sin clave ajena | Allí son `Long` |
| `work_element` | `uuid` propio + único `(type, source_entity_id)` | El id de `mto-configuration` se repite entre perfil, ménsula, seccionador y aislador |
| Equipos y personas de `mto-resources` | su mismo `uuid` como clave primaria | El mismo id en los dos lados |
| Material, almacén, proyecto de `mto-stock` | `uuid` sin clave ajena | Allí son UUID |

## Reglas que decide la base

La idempotencia y el orden se deciden dentro de la sentencia que escribe, nunca leyendo y escribiendo
después: `insert ... on conflict`, `update ... where` con su recuento de filas, índices únicos parciales.
