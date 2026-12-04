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
