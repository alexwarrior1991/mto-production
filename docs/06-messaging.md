# Mensajería

RabbitMQ, el de `mto-platform`. Todo se apaga con `app.rabbitmq.enabled=false` (los tests).

## Lo que consume

Las colas son de este servicio, con su DLX y su DLQ, `classic` por defecto o `quorum` con
`app.rabbitmq.queues.type` (`ConsumerQueueProperties`). Los exchanges son de cada emisor y se redeclaran
con sus mismos atributos.

| De | Exchange | Cola | Clave | Para qué |
|---|---|---|---|---|
| `mto-configuration` | `mto.master-data.exchange` | `mto.production.master-data.queue` | `mto.master-data.#` | Qué hay que construir: `profile`, `cantilever`, `disconnector`, `section-insulator` y el borrado de una `track`; lo demás se ignora |
| `mto-resources` | `mto.resources.exchange` | `mto.production.resources.queue` | `mto.resources.team.*` | Quién construye: los equipos de construcción |

Cada consumidor comprueba la firma, que el sobre trae lo mínimo y que viene de quien dice; lo que no tiene
arreglo va a la DLQ sin reintentos. Lo demás entra por el **inbox** idempotente (`inbox_message`, único por
`(message_id, source_service)`) y el despachador lo lleva al manejador de su entidad; una entidad sin
manejador no es un error.

Una ménsula cambiada no vuelve a publicar su perfil, así que las ménsulas se siguen por su propio evento;
el evento del perfil da de alta las que lista, que es lo que trae el republicado.

**Carga inicial**: el republicado de cada productor
(`POST /api/v1/configuration/master-data/republish?entity=profile&trackId=`, `POST /actuator/republish` de
`mto-resources`). Un duplicado tardío lo para la marca de secuencia de cada upsert, no el inbox, que se
purga (`app.inbox.*`: 30 días lo procesado, 90 lo fallido).

## Lo que publica

`mto.production.exchange` (topic, durable; ninguna cola aquí), clave `mto.production.<entidad>.<evento>`,
con el sobre `AsynchronousMessage` de los hermanos (`actor`, `correlationId`) y `data` como `DomainEvent`.
`DomainEventPublisher.publish` es la única puerta y se llama dentro de la transacción de negocio: el evento
va a `outbox_message` y el relay lo publica después con publisher confirms.

Eventos previstos (fase 2): `daily-report.submitted`, `daily-report.approved`, `daily-report.rejected` y
`milestone.reached`. **Las claves solo se añaden**; un evento o una clave nuevos cambian su ejemplo en
`docs/messaging/examples/` en el mismo commit.

## Los contratos copiados

Los ejemplos que versiona cada productor están copiados en `src/test/resources/contracts/<productor>/` y
`MessagingLayerTest` los lee con el convertidor del canal: un cambio de esos ejemplos se copia aquí en el
mismo cambio.
