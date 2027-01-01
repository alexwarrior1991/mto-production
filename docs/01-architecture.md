# Arquitectura

Spring Boot 4.2 / Java 25, las mismas tres capas que `mto-resources` y `mto-maintenance` bajo
`com.alejandro.mtoproduction`:

- `domain/model` — reglas sin framework (qué actividad aplica a qué elemento, las transiciones de un
  parte, el avance previsto). Devuelven el motivo en vez de lanzar: quien llama decide 400 o 409.
- `application` — `dto` (un paquete por recurso), `service` + `service/impl` (implementaciones
  package-private tras interfaces públicas), `mapper` (MapStruct, entidad → respuesta), `exception`.
- `infrastructure` — `persistence` (entidades, repositorios con SQL nativo condicional, Envers), `web`
  (controladores, merge-patch, el manejador de errores), `messaging/rabbitmq` (los dos consumidores) y
  `messaging/outbox`.
  También `export`: el panel como `.xlsx` (POI) y como PDF (OpenPDF), que solo se conocen ahí.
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
| Informes en `.xlsx` y PDF | `application/dto/export`, `ReportExportService`, `infrastructure/export`: las piezas de `mto-maintenance`, solo con lo que usa el panel (sin los dibujos de vías ni los informes de tablas), y con la curva y las barras de avance de más |
| Auditoría | `AuditableEntity`, `VersionedEntity`, `persistence/audit`, `EntityAuditService` |

No se copiaron las operaciones de fondo (`BudgetedOperations`): nada aquí tarda lo bastante.

## Hilos

Hilos virtuales activos (`SPRING_THREADS_VIRTUAL_ENABLED`): el límite es el pool de conexiones
(`DATABASE_POOL_MAX_SIZE`, 10). Los `@Scheduled` corren en un pool de 4 (`SchedulingConfiguration`,
`SPRING_TASK_SCHEDULING_POOL_SIZE`), con hilos virtuales o sin ellos, porque el planificador de Boot corre
todos los `fixedDelay` en un solo hilo y un relay que esperaba al broker paraba a los demás.
`outbox-dispatch` sigue siendo un hilo de plataforma a propósito.
Una petición espera una conexión como mucho `spring.datasource.hikari.connection-timeout`
(`DATABASE_POOL_CONNECTION_TIMEOUT`, 10000 ms, por debajo de los 15 s del gateway; el valor por defecto de
Hikari son 30 s): pasado, 503 `APP-503` con `Retry-After`, en vez de seguir esperando, y confirmando,
después de que el gateway haya contestado 504 por ella.

La conexión con el broker también se abre con plazo: `spring.rabbitmq.connection-timeout`
(`SPRING_RABBITMQ_CONNECTION_TIMEOUT`, 5 s) en vez de los 60 s que el cliente de RabbitMQ espera por defecto a un
host que no enruta (su saludo AMQP con un broker que acepta y no contesta ya se corta a los 10 s). Lo esperan el
relay del outbox y los contenedores de listeners al reconectar, nunca una petición.

## Las llamadas a Keycloak y sus plazos

Nada espera a Keycloak sin plazo, ni más que el gateway (15 s):

| Llamada | Plazo | Property (variable) |
|---|---|---|
| El JWK Set con el que se validan los JWT (perezoso, cacheado por Spring Security) | conexión 2 s, lectura 3 s (por defecto son 30 s + 30 s) | `app.keycloak.http.jwk-set-connect-timeout`, `jwk-set-read-timeout` (`KEYCLOAK_JWK_SET_*`) |
| El token de `mto-production-svc` (`client_credentials`) | conexión 2 s, la respuesta entera 5 s (el cliente por defecto de Spring Security **no** tiene plazo) | `app.keycloak.http.token-connect-timeout`, `token-read-timeout` (`KEYCLOAK_TOKEN_*`) |

`KeycloakHttpClients` (el mismo de `mto-resources`) los construye como Spring Security construye los suyos
(los mismos conversores y el manejador de errores de OAuth2 para el token, el mismo `RestTemplate` para el
JWK Set) y solo añade los plazos; un plazo a cero impide arrancar. Un token que no llega a tiempo es un
`OAuth2AuthorizationException`, que `RestClientStockClient` da como almacén no disponible: la línea queda
`FAILED` y se reintenta. Un JWK Set que no se puede descargar es un 401 para esa petición, como antes, solo
que antes: `withJwkSetUri` no expone la tolerancia a caídas de Nimbus, así que no la hay.

## Las llamadas a mto-stock y sus plazos

| Qué | Plazo | Property (variable) |
|---|---|---|
| Una llamada | conexión 2 s; la respuesta **entera** 8 s (el `HttpClient` de la JDK que construye Boot: no es el plazo de cada lectura del socket, y un almacén que contesta a cuentagotas también se corta) | `app.stock.connect-timeout`, `read-timeout` (`APP_STOCK_CONNECT_TIMEOUT`, `APP_STOCK_READ_TIMEOUT`) |
| Una llamada con su token, dentro del circuito | 10 s | `app.stock.circuit-breaker.timeout` (`APP_STOCK_CB_TIMEOUT`) |
| Toda la conversación de una petición (enviar un parte, sincronizar una línea) | 10 s | `app.stock.sync.deadline` (`APP_STOCK_SYNC_DEADLINE`) |

El circuito `stock` es el de `mto-maintenance` (Spring Cloud CircuitBreaker sobre Resilience4j,
`app.stock.circuit-breaker.*`, `APP_STOCK_CB_*`): abre con el 50 % de fallos de las últimas 10 llamadas (5 como
mínimo) y prueba otra vez a los 30 s. Solo cuentan las caídas (sin red, plazo, 5xx, la cuenta de servicio
rechazada o sin token); un rechazo de negocio (un 4xx que no sea 401, 403, 408 o 429) no cuenta, porque el
almacén respondió. Abierto, la llamada falla al instante como una caída más. Con hilos virtuales cada llamada
corre en uno (`stock-circuit-N`, `StockCircuitBreakerExecutorConfiguration`).

La conversación de una petición corre en un hilo virtual (`stock-sync-N`) que no toca la base; el hilo de la
petición la espera hasta el plazo y es el único que escribe, con su usuario. Lo que se queda sin salir lo recoge
la vuelta programada (`StockSyncRetryConfiguration`, `app.stock.sync-retry.interval`, 5 min;
`docs/02-domain-model.md`, *Material*), una sola a la vez en todo el despliegue.

Sin `lock_timeout` global, a propósito. Las esperas en cerrojos son parte de las reglas (toda escritura
sobre un parte empieza por su fila bloqueada, los metros de un cantón se cuentan con la suya, el turno de
los hitos de un paquete) y duran lo que una escritura corta; el outbox y el inbox reclaman con
`skip locked`. Un plazo global convertiría una escritura que esperó a otra en un error que el cliente tendría
que repetir. Lo que acota una petición es el plazo de conexión de arriba y el gateway.

## Puertos

`dev`: **8091**. El contenedor escucha en 8080 y `mto-platform` lo publica en 8091. Detrás del gateway el
prefijo público es `/api/production`, que se reescribe a `/api/v1/production`.
