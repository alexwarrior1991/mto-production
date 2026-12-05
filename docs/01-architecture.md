# Arquitectura

Spring Boot 4.1 / Java 25, las mismas tres capas que `mto-resources` y `mto-maintenance` bajo
`com.alejandro.mtoproduction`:

- `domain/model` — reglas sin framework (qué actividad aplica a qué elemento, las transiciones de un
  parte, el avance previsto). Devuelven el motivo en vez de lanzar: quien llama decide 400 o 409.
- `application` — `dto` (un paquete por recurso), `service` + `service/impl` (implementaciones
  package-private tras interfaces públicas), `mapper` (MapStruct, entidad → respuesta), `exception`.
- `infrastructure` — `persistence` (entidades, repositorios con SQL nativo condicional, Envers), `web`
  (controladores, merge-patch, el manejador de errores), `messaging/rabbitmq` (los dos consumidores) y
  `messaging/outbox`.
- `configuration` — seguridad (resource server de Keycloak), `rabbitmq`, `messaging` (firma), `outbox`,
  `inbox` (su purga), `scheduling`, auditoría JPA, OpenAPI, `Clock`.

## Piezas comunes con los hermanos

Copiadas de `mto-resources` (que a su vez copia el outbox de `mto-configuration`), con sus tests. Un
cambio en el origen se trae aquí:

| Pieza | Dónde |
|---|---|
| Outbox (relay con reclamo renovado, confirms, reintentos, métricas, purga, endpoint) | `infrastructure/messaging/outbox`, `configuration/outbox` |
| Inbox idempotente y su purga | `InboxMessage*`, `IdempotentIncomingEventProcessor`, `DispatchingIncomingEventHandler`, `configuration/inbox` |
| Sobre de los eventos y firma | `application/dto/messaging`, `configuration/messaging` |
| Colas `classic` o `quorum` | `ConsumerQueueProperties` |
| Seguridad | `configuration/security` |
| Errores y paginación | `GlobalExceptionHandler`, `ApiErrorResponse`, `PageResponse` |
| Merge-patch | `MergePatch`, `MergePatchArgumentResolver`, `PatchRules` |
| Auditoría | `AuditableEntity`, `VersionedEntity`, `persistence/audit`, `EntityAuditService` |

No se copiaron las operaciones de fondo (`BudgetedOperations`): nada aquí tarda lo bastante.

## Hilos

Hilos virtuales activos (`SPRING_THREADS_VIRTUAL_ENABLED`): el límite es el pool de conexiones
(`DATABASE_POOL_MAX_SIZE`, 10). Los `@Scheduled` corren en un pool de 4 (`SchedulingConfiguration`,
`SPRING_TASK_SCHEDULING_POOL_SIZE`), con hilos virtuales o sin ellos, porque el planificador de Boot corre
todos los `fixedDelay` en un solo hilo y un relay que esperaba al broker paraba a los demás.
`outbox-dispatch` sigue siendo un hilo de plataforma a propósito.

## Puertos

`dev`: **8091**. El contenedor escucha en 8080 y `mto-platform` lo publica en 8091. Detrás del gateway el
prefijo público es `/api/production`, que se reescribe a `/api/v1/production`.
