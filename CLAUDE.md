# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Proyecto

`mto-production`: control de producción de la obra de catenaria del dominio `MTO`. Una API
**Spring Boot 4.2 / Java 25** en la que los equipos de construcción registran cada día lo que han hecho (el
parte diario) y que da el avance por actividad, vía y paquete de ejecución (EP) frente a lo previsto.
`README.md` es la referencia operativa; `docs/` va numerado y en orden de lectura
(`05-development-roadmap.md` dice qué fase está hecha); `keycloak/README.md`, el lado del realm.

⚠️ `mto-configuration`, `mto-resources`, `mto-stock`, `mto-notification`, `mto-gateway`, `mto-frontend` y
`mto-backoffice` son **repos hermanos independientes**. **Qué hay que construir** es de `mto-configuration`
y **quién construye**, de `mto-resources`: llegan por evento y aquí solo se guarda una foto. Nada de ellos
se remodela aquí, y este servicio nunca escribe en ellos.

⚠️ La infraestructura local (PostgreSQL, RabbitMQ, Keycloak, el colector de trazas) la levanta
`mto-platform`. `compose.yaml` aquí trae **solo la aplicación**.

Documentación en castellano, código en inglés, comentarios en castellano, commits en castellano.

## Comandos

```bash
./mvnw compile
./mvnw test                                   # Docker para Testcontainers, o TEST_DATABASE_* hacia un PostgreSQL
./mvnw test -Dtest=MessagingLayerTest
./mvnw spring-boot:run                        # perfil dev: puerto 8091, Swagger abierto
```

Entorno local: `cd ../mto-platform && docker compose --profile all up -d && ./keycloak/apply-partials.sh`.
Perfiles `dev` (por defecto), `test`, `prod`. Puerto **8091** (`dev`); el contenedor escucha en 8080.
Detrás del gateway el prefijo es `/api/production`. Hilos virtuales activos
(`SPRING_THREADS_VIRTUAL_ENABLED`); los `@Scheduled` corren en un pool de 4 (`SchedulingConfiguration`),
con hilos virtuales o sin ellos, porque el planificador de Boot corre todos los `fixedDelay` en un solo
hilo; `outbox-dispatch` sigue siendo un hilo. Flyway al arrancar, Hibernate `ddl-auto: validate`: todo
cambio de esquema es una migración nueva, y una que cambia una tabla auditada cambia su gemela `_aud`.

## Arquitectura

Tres capas bajo `com.alejandro.mtoproduction`, el mismo reparto que `mto-resources`:

- `domain/model` — reglas sin framework; devuelven el motivo en vez de lanzar.
- `application` — `dto` (un paquete por recurso), `service` + `service/impl` (impls package-private),
  `mapper` (MapStruct, entidad → respuesta), `exception`.
- `infrastructure` — `persistence` (entidades, repositorios, Envers), `web` (controladores, merge-patch,
  el manejador de errores; `ProductionApiPaths`, las rutas en un solo sitio), `messaging/rabbitmq`
  (`MasterDataEventConsumer`, `ResourcesEventConsumer`), `export` (el panel en `.xlsx` y PDF, las piezas de
  `mto-maintenance`), `messaging/outbox` (copia del de
  `mto-configuration`, la misma que llevan los hermanos), `stock` (`RestClientStockClient`, una copia
  reducida del de `mto-maintenance`, con su circuito `stock`), `persistence/repository/SessionAdvisoryLock`
  (el de `mto-maintenance`).
- `configuration` — seguridad (también `KeycloakHttpProperties`, `app.keycloak.http.*`, y
  `KeycloakHttpClients`, los de `mto-resources`: el token y el JWK Set con plazo), `rabbitmq`, `messaging`
  (firma), `outbox`, `inbox`, `scheduling`, `stock` (`StockProperties`, `app.stock.*`, el cliente con la
  cuenta de servicio `mto-production-svc`, su circuito y `StockCircuitBreakerExecutorConfiguration`;
  `StockSyncProperties`, `app.stock.sync.*`; `StockSyncRetryConfiguration`, la vuelta de reintento),
  `reports` (`ReportProperties`, `app.reports.time-zone`), auditoría JPA, OpenAPI, `Clock`.

Las piezas comunes están copiadas de `mto-resources` con sus tests (`docs/01-architecture.md` dice cuáles):
un cambio en el origen se trae aquí con los mismos nombres. No se copiaron las operaciones de fondo.

### Reglas que no se rompen

- **`mto-configuration` manda en qué existe; `mto-production`, en qué está hecho.** Lo que hay que
  construir (`work_element`) es una foto que solo escriben los manejadores de datos maestros, con SQL
  nativo y la marca de `sequenceNumber` dentro del `WHERE`; nunca leer y luego escribir, nunca por la API.
  Un `DELETED` desactiva; lo ya registrado sobre el elemento no se borra. El de uno que nunca se vio deja su
  lápida (desactivado, con su marca), para que un alta más vieja que llegue después no lo dé de alta.
- **La clave de un elemento es `(type, source_entity_id)`**, no el id solo: en `mto-configuration` el id se
  repite entre perfil, ménsula, seccionador y aislador.
- **Las ménsulas se siguen por su propio evento**: una ménsula cambiada no vuelve a publicar su perfil. El
  evento del perfil da de alta las que lista, que es lo que trae el republicado.
- **Solo los equipos `CONSTRUCTION`** de `mto-resources` se guardan; los de mantenimiento se ignoran, y uno
  que deja de ser de construcción se desactiva. Sus personas (con su `userId`) y sus vehículos (`vehicles`,
  `V15`; sin la clave en el evento, su `defaultVehicle`) van en `jsonb`, y `usernames` es de lo que sale el
  ámbito.
- **La flota es otra foto** (`fleet_vehicle`, `V15`, `ResourcesVehicleHandler`, `mto.resources.vehicle.*` en la
  misma cola con un segundo binding): lo mínimo de cada vehículo, con su marca dentro del upsert. Un parte nace
  con la dotación y los vehículos de su equipo; a sus personas solo se añade quien es de un equipo **activo**, y
  a sus vehículos (`PUT /daily-reports/{id}/vehicles`, la lista entera, vacía si se quiere) solo uno **activo**
  de la flota, sea o no del equipo. Lo que ya estaba en el parte se queda: es una copia de aquel día.
- **El paquete de una vía lo dicen sus perfiles** (la vista `track_execution_package`): un cantón, un
  seccionador y un aislador no lo traen. El perfil lo propaga a los seccionadores y aisladores de su vía.
- **A qué perfiles aplica una actividad se decide en dos sitios que dicen lo mismo**: `WorkElement.admits`
  (al registrar) y `APPLIES` de `ProgressQueryRepository` (al contar). `WITH_ANCHORAGE` es «con macizo de
  anclaje» (`anchorageFoundation`), no cualquier anclaje; `WITH_TENSIONING`, «donde se ancla la catenaria», lo
  dicen los códigos de anclaje (`WireRunPlanner.isCatenaryTermination` y su expresión regular en SQL). Una
  aplicabilidad nueva va a los dos, y a `docs/02-domain-model.md`.
- **La propuesta de cantones sigue el diseño del OCS** (`WireRunPlanner`): delimitan un cantón los anclajes de
  sustentador e hilo de contacto, dos consecutivos se solapan (los anclajes van de dos en dos, a menos de
  300 m) y ninguno pasa de 1.400 m (se propone con su `warning`). Es una propuesta: nunca guarda nada. En una vía
  con catenaria rígida (`planTrack`) se parte por sistema: la rígida va de solape a solape (`OVERLAP`) hasta la
  transición, sin longitud máxima, y la dicen sus soportes; lo que va con poste sale de sus anclajes y llega hasta la
  rígida, y es flexible o tranviaria según el `system` que se pida. Un perfil sin tipo de soporte
  (`support_type_code`, `V14`) es del sistema del anterior. Sin rígida, la propuesta es la de siempre.
- **El `code`, el `scope`, la `applicability` y la `stage` de una actividad no cambian nunca** (`updatable = false`): lo
  ya registrado se mide con ellos. Por la API solo cambian su nombre, su orden, su peso y si está activa.
- **El avance no se guarda: se calcula** (hecho / aplicable) con una consulta agregada, y **en un solo sitio**:
  `WorkProgress` (con `ActivityWork`, una actividad en un ámbito), que `WorkReader` lee de la base y que usan el resumen,
  cada vía, su mapa y el panel. Una cifra nueva del avance sale de ahí, nunca de otra consulta.
- **El panel** (`GET /progress/dashboard`, `ProductionDashboardServiceImpl` → `ProductionDashboardAssembler`) cuenta lo
  mismo con fechas (`ProgressQueryRepository.findDone`, las condiciones de `PROGRESS`: un cambio en una va a las dos).
  Lo puesto a mano no tiene fecha: cuenta desde el principio y no es de ningún mes. Un parte con la fecha adelantada
  cuenta ya. Los partes y las horas del periodo, `ProductionDashboardRepository`.
- **Los nombres de paquetes y vías son una foto** (`infrastructure_name`, `V18`, `InfrastructureNameSynchronizer`), para
  lo que se imprime: con la marca dentro del upsert, y un borrado no los quita. Donde no hay nombre la API dice nulo.
- **Un informe es un `ReportDocument`** (figuras y tablas, sin saber el formato) que `DashboardReportLayout` arma con la
  respuesta ya calculada, fuera de la transacción, y que escribe el `ReportExporter` de su formato. POI y OpenPDF solo se
  importan en `infrastructure/export`. Va **en inglés** (`ReportLabels`; una actividad, por su código), y sus colores
  (`ReportTone`) son los de las dos aplicaciones: un cambio en uno se lleva a los otros.
- **El mapa de una vía llega dibujable** (`GET /tracks/{trackId}/map`, `TrackMapAssembler`): las posiciones sobre
  el eje de los postes, los carriles de los cantones y el estado de cada parte se calculan aquí
  (`TrackMapLayout`), para que las dos aplicaciones solo dibujen; con unas pocas lecturas, nunca una por poste. La
  fase de una actividad (`stage`, `V9`) es lo que pinta de un poste, y como su `scope`, no cambia nunca.
- **Una línea de un cantón puede decir entre qué KP se tendió** (`from_kp`, `to_kp`, `V10`: los dos o ninguno, dentro
  del cantón). Es opcional a propósito: lo de antes sigue valiendo por sus metros. El mapa pinta cada vano con lo
  que esos tramos cubren (`TrackMapLayout.covers`); lo que no dice dónde se supone tendido desde el inicio del cantón,
  llenando lo que los tramos dichos dejan libre (`TrackMapLayout.coverage`, `assumed`), y con lo mismo salen los
  `segments` de cada cantón, que es con lo que se pinta su banda.
- **Cada tramo de tendido dice su sistema, y cada actividad de tendido, a cuáles aplica** (`wire_run.system` y
  `work_activity.wire_systems`, `V13`; `WireSystem`, `WorkActivity.appliesTo`): flexible, tranviaria, rígida, feeder o
  retorno. El avance (`ProgressQueryRepository`), el registro (`recordOnWireRun`, 400), la tira y el mapa cuentan
  cada actividad solo sobre los tramos de sus sistemas, y solo la catenaria da estado a un vano. Un soporte de
  catenaria rígida (`work_element.rigid`, del `supportType` del perfil, que hereda su ménsula) no lleva poste ni
  ménsula: `CONVENTIONAL` y `RIGID` van, como toda aplicabilidad, a `WorkElement.admits` y a `APPLIES`. Una actividad
  nueva de tendido dice sus sistemas en su migración; el sistema de un tramo solo cambia sin nada registrado.
- **Las estaciones de una vía son todas las de `track.stationIds`** (`track_station`, `V11`, que escribe el manejador
  de perfiles con cada evento aplicado, por SQL nativo): el mapa de una estación enseña también la vía que la tiene
  en segundo lugar. `work_element.station_id` sigue siendo la primera.
- **Lo que decide la base lo decide dentro de la sentencia**: un elemento se hace una vez por actividad
  (índice único parcial), los metros de un cantón no pasan de su longitud (con su fila bloqueada), un parte
  por equipo, fecha y turno.
- **Crear un parte, registrar avance y apuntar material admiten `Idempotency-Key`** (`IdempotentRequests`,
  `idempotent_request`, `V16`: la pieza de `mto-stock`, más simple), para quien escribe desde la obra
  (`mto-mobile`) y se queda sin respuesta. `claim` es **lo primero de la transacción de la escritura**, antes
  de bloquear el parte: un `insert … on conflict do nothing` cuyo recuento es la respuesta. Ya hecha y con el
  mismo cuerpo, se devuelve lo que creó, tal como está ahora y sin volver a comprobar nada; con otro cuerpo,
  409 `IDEM-001`. Una escritura rechazada se lleva su clave al revertir. La clave es del usuario del token y
  de la operación, y se purga a los 30 días (`app.idempotency.*`, apagada en los tests, que la llaman). Una
  escritura nueva que no se pueda repetir sin duplicar la reclama igual.
- **Toda escritura sobre un parte empieza por su fila bloqueada** (`DailyReportRepository.findByIdForUpdate`),
  y dentro del ámbito de quien escribe (`ProductionScope`, 403 `SCP-403`). Solo un borrador se edita; tocar
  sus personas o sus líneas sube su versión.
- **Lo que cuenta en el avance es lo de un parte enviado o aprobado, y lo puesto a mano.** Un borrador ocupa (el
  elemento ya no se puede registrar en otro parte) pero no cuenta; rechazar un parte lo devuelve a borrador.
- **Lo puesto a mano es una línea de avance sin parte** (`progress_marking`, `V17`; `ProgressMarkingServiceImpl`), para
  lo que ya estaba hecho antes de la aplicación: `progress_entry` es de un parte **o** de una marca
  (`chk_progress_entry_origin`), así que toda consulta sobre ella une el parte con `left join` y una línea sin parte
  cuenta (`ProgressQueryRepository.COUNTED`). `ProgressMarkingRepository`, con SQL nativo, es la única puerta a esas
  líneas: marcar solo rellena lo que falta y desmarcar solo quita lo puesto a mano. No es de ningún equipo (no sale en
  Rendimientos), no gasta material y no publica hitos (`MilestoneRecorder.recordManual` los apunta sin parte, y
  `forgetManual` los olvida). Qué trozos faltan de un cantón lo dice `WireRunFill`. Pide supervisar **y** escribir.
- **El orden de las actividades avisa, no bloquea**: la línea se guarda y su respuesta trae `warning`.
- **Un hito se publica una vez, y no se pierde**: quien envía un parte toma primero el turno de su paquete
  (`ProgressQueryRepository.lockMilestones`, un bloqueo consultivo de transacción), para que dos envíos a la vez
  se vean; después lo decide la fila de `progress_milestone` (`on conflict do nothing`), y no
  se retira.
- **`StockClient` es la única puerta a `mto-stock`, y nunca se llama con una transacción abierta.** El
  material de un parte sale del almacén al enviarlo, después de confirmar el envío (`DailyReportController`
  → `MaterialUsageService.syncReport`): cada paso es su transacción corta y entre ellas va la llamada. La
  salida es idempotente por su línea (`mto-production:material-usage:<id>`) y su cuerpo no cambia entre
  intentos (sin hora; el proyecto, guardado en la línea, y sin él no se pide: la línea espera `PENDING`). Toda
  salida lleva además su origen, `origin {type: PRODUCTION_REPORT, id, code}` (`StockClient.StockOrigin`, el id
  y el código del parte, los dos o ninguno), con el que Almacén enlaza el movimiento al parte; la referencia
  externa sigue siendo el código, y en `mto-stock` el origen no cuenta en la huella de la clave, así que no se
  añade nada más al cuerpo sin mirarlo: cualquier otra clave nueva convertiría el reintento de una salida en
  duda en un 409 `IDEM-001`. Un
  almacén que no contesta (`FAILED`) o dice que no (`REJECTED`) nunca falla el parte, y la pasada del envío para
  en la primera línea sin respuesta; lo que ya salió (`SYNCED`) no se vuelve a pedir, y ni eso ni lo que se
  quedó sin respuesta se quita (`MaterialUsageServiceImpl.requireRemovable`, que también guarda el borrado del
  parte). Con
  `app.stock.enabled=false` (los tests) el cliente es el `NoOpStockClient`.
- **Nada espera a `mto-stock`, a Keycloak ni a una conexión más que el gateway (15 s)**
  (`docs/01-architecture.md`). La conversación con el almacén de una petición corre en otro hilo
  (`MaterialUsageServiceImpl.Conversation`, que no toca la base) y el de la petición, el único que escribe, la
  espera como mucho `app.stock.sync.deadline` (10 s): la línea en el aire queda `FAILED`, las no pedidas siguen
  `PENDING`. Cada llamada tiene un plazo total (`app.stock.read-timeout`, el `HttpClient` de la JDK; nunca
  `SimpleClientHttpRequestFactory`, cuyo plazo es de cada lectura) y pasa por el circuito `stock`, que solo
  cuenta las caídas (`RestClientStockClient.isRejection` no). El gestor de tokens hecho a mano lleva
  `KeycloakHttpClients.clientCredentialsProvider`, y el `JwtDecoder`, `jwkSetRestOperations`. Hikari espera una
  conexión 10 s y después es 503 `APP-503`. Sin `lock_timeout` global.
- **Una línea queda en duda antes de que su salida viaje** (`MaterialUsageServiceImpl.arm`: `FAILED` con su
  proyecto, con el parte bloqueado), y el resultado sustituye la marca. `FAILED` es «pudo salir» y no se quita
  (`inDoubt`); lo que seguro no viajó sigue o vuelve a `PENDING`: sin proyecto, no empezada al cumplirse el
  plazo, o una `StockNotCalledException` (`RestClientStockClient.neverLeft`: el circuito abierto, sin token de
  Keycloak, o sin conexión con `mto-stock`: rechazada, sin abrirse en su plazo, host sin resolver; para el
  circuito esos fallos siguen contando como caída). Un plazo de lectura, una conexión cortada o un 5xx pudieron
  viajar: `FAILED`. Lo que no es «salió» solo se apunta si la línea sigue con la `version` que dejó la marca
  de esa conversación (`Armed.version`, que cada marca sube): otra que la volvió a marcar tiene su salida en el
  aire. Un camino nuevo que pida una salida la marca antes.
- **Lo que no salió del almacén se reintenta solo, una vuelta a la vez** (`StockSyncRetryServiceImpl`, cada
  `app.stock.sync-retry.interval`): las líneas `FAILED` o `PENDING` de partes enviados o aprobados que llevan
  un minuto sin cambiar, y las `FAILED` (en duda) también de un borrador, nunca las `REJECTED`; un proyecto se
  busca una vez por vuelta; para en la primera que el almacén no contesta y la vuelta
  siguiente sigue por la de después; bajo el cerrojo de sesión de `SessionAdvisoryLock`. Un camino nuevo que
  pida una salida usa la clave de su línea y el mismo cuerpo. Apagada en los tests
  (`app.stock.sync-retry.enabled=false`), que la llaman.
- **Quitar una línea de un parte es `production-write`**, no `production-delete`: su regla va antes que la
  del `DELETE` en la cadena.
- **Los nombres y los `values` de cada evento viven en `ProductionEvents`** y en ningún otro sitio.
- **Supervisar no sustituye a escribir**: lo que es de quien supervisa pide `production-supervise` **y**
  `production-write` (`SUPERVISE_AND_WRITE` en `SecurityConfiguration`). Ningún permiso implica otro, y
  cualquier escritura sin regla bajo la API se deniega.
- **`DomainEventPublisher.publish` es la única puerta de los eventos propios, y se llama dentro de la
  transacción de negocio**. Las claves de un evento solo se añaden; uno nuevo cambia su ejemplo en
  `docs/messaging/examples/` en el mismo commit.
- **Las colas de un servicio son de quien las consume**: aquí se declaran las dos propias y solo el
  exchange `mto.production.exchange`.

### Seguridad

Resource server del realm `mto`, audiencia `mto-production-api`. Roles de cliente `production-read`,
`production-write`, `production-supervise`, `production-delete`, `ops-metrics`, `ops-write`; los de realm,
solo como `ROLE_REALM_*`. Un rol nuevo va a `SecurityRoles` **y** a
`keycloak/mto-production-partial-import.json`.

### Tests

Una clase por capa; se añaden métodos, no clases: `MtoProductionApplicationTests` (el contexto entero con
Tomcat contra un PostgreSQL real, los hilos virtuales y que un `@Scheduled` bloqueado no para a los demás),
`ApiAuthorizationRulesTest` (controladores sonda en las rutas reales), `SecurityLayerTest`,
`MessagingLayerTest` (los dos consumidores, la topología y los ejemplos de los productores copiados en
`src/test/resources/contracts/`), `BusinessLayerTest` (los servicios y los manejadores, y las escrituras con `Idempotency-Key`, **contra un
PostgreSQL real** con el contexto entero y un `RecordingEventPublisher` `@Primary`, como en `mto-resources`:
las reglas son de filas; cada caso crea lo suyo con ids aleatorios porque la base se comparte, y los
ejemplos de los productores pasan por el manejador real hasta la fila; lo que solo decide la base se prueba
con dos hilos a la vez, `runAtOnce`; quien escribe se fija con `actAs(usuario, roles)`),
`ReportExportLayerTest` (el panel de `support/DashboardSamples` en `.xlsx` y PDF, abiertos con POI y OpenPDF; con
`REPORT_SAMPLES_DIR` deja los ficheros para mirarlos) y `ReportExportControllerMockMvcTest` (sus formatos y cabeceras por HTTP),
`MessagingContractExamplesTest` (un JSON por evento publicado), `DomainModelTest`,
`JpaEntityModelTest` (qué se audita y que las fotos son `@Immutable`), `StockClientTest` (el contrato con
`mto-stock` contra un `MockRestServiceServer`: rutas, cuerpos, el origen de una salida con sus tres claves, un rechazo con su código y una caída; el
circuito, que un rechazo no abre; y el cliente como lo arma su configuración contra un servidor local: un
Keycloak que acepta la petición de token y no contesta, y un almacén que contesta a cuentagotas; en
`BusinessLayerTest` el almacén es un `FakeStockClient` `@Primary`, apagado salvo en sus casos, entre ellos el
plazo del envío y la vuelta de reintento con su cerrojo) y los tests propios del outbox bajo
`infrastructure/messaging/outbox`. `support/PostgreSQLTestContainer` levanta `postgres:17-alpine` o usa
`TEST_DATABASE_URL`/`TEST_DATABASE_USERNAME`/`TEST_DATABASE_PASSWORD`; sin ninguna de las dos cosas el
test se omite.
