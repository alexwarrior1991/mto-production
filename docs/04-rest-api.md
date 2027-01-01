# API REST

Base `/api/v1/production`; detrás del gateway, `/api/production`. Swagger en `/swagger-ui.html` (`dev`).

> Estado: todo lo de este documento está hecho, salvo las líneas de material de un parte
> (`/daily-reports/{id}/materials`), que llegan con la fase 4.

## Recursos

| Recurso | Rutas |
|---|---|
| Elementos | `GET /elements` (paginado: `search`, `type`, `trackId`, `executionPackageId`, `enabled`; por defecto en el orden físico de su vía), `GET /elements/{id}` |
| Equipos | `GET /teams` (la lista entera: `active`, `executionPackageId`), `GET /teams/{id}`; cada uno con sus `vehicles [{id, code, main}]` y, en cada persona, su `userId` |
| Flota | `GET /vehicles` (la lista entera, por código: `active`): `{id, code, name, typeCode, typeName, mobility, active, available, operationalStatus}` |
| Actividades | `GET /activities` (el catálogo entero, en su orden), `GET /activities/{code}`, `PATCH /activities/{code}` (nombre, orden, peso, activa), `GET /activities/{code}/revisions` |
| Cantones | `GET /wire-runs` (paginado: `search`, `trackId`, `enabled`), `GET /wire-runs/{id}`, `POST /wire-runs`, `PATCH /wire-runs/{id}`, `DELETE /wire-runs/{id}`, `GET /wire-runs/proposals?trackId=&anchorageCode=&system=` (cada propuesta dice su `system`; sin `anchorageCode`, `system` es `FLEXIBLE` o `TRAMWAY`, 400 si no), `POST /wire-runs/proposals` (`{"trackIds": [...], "system"}`: da de alta de una vez los propuestos de unas vías que no tienen ninguno de catenaria; los que traen `warning` vuelven en `toReview` sin crear), `GET /wire-runs/{id}/revisions` |

| Partes | `GET /daily-reports` (paginado: `search`, `teamId`, `executionPackageId`, `status`, `shift`, `from`, `to`), `GET /daily-reports/{id}`, `POST /daily-reports`, `PATCH /daily-reports/{id}`, `DELETE /daily-reports/{id}`, `PUT /daily-reports/{id}/people`, `PUT /daily-reports/{id}/vehicles`, `POST /daily-reports/{id}/entries`, `DELETE /daily-reports/{id}/entries/{entryId}`, `POST /daily-reports/{id}/materials`, `DELETE /daily-reports/{id}/materials/{lineId}`, `POST /daily-reports/{id}/materials/{lineId}/sync`, `POST .../submit`, `POST .../approve`, `POST .../reject`, `GET .../revisions` |
| Avance | `GET /progress?executionPackageId=`, `GET /progress/tracks?executionPackageId=&stationId=` (con `stationId`, solo las vías que pasan por esa estación, sea la primera de la vía o no), `GET /progress/teams?from=&to=`, `GET /tracks/{trackId}/progress`, `GET /tracks/{trackId}/map` |
| Panel | `GET /progress/dashboard?executionPackageId=&trackId=&from=&to=&format=` (`json`, el de por defecto, `xlsx` o `pdf`) |
| Avance a mano | `GET /progress/markings/status?executionPackageId=&trackId=&trackId=`, `POST /progress/markings`, `POST /progress/markings/clear`, `GET /progress/markings?executionPackageId=` (paginado, lo más reciente primero), `POST /progress/markings/{id}/undo` |
| Objetivos | `GET /targets?executionPackageId=`, `PUT /targets/{executionPackageId}/{activityCode}`, `DELETE /targets/{executionPackageId}/{activityCode}` |

Un parte trae `vehicles [{vehicleId, code, name}]`, por código. `PUT /daily-reports/{id}/vehicles` con
`{"vehicleIds": [...]}` sustituye la lista entera (vacía la deja sin ninguno; 20 como mucho) y devuelve el parte:
con `production-write`, solo en borrador (409 `RPT-001`), dentro del ámbito de quien escribe (403 `SCP-403`), y
400 si un vehículo va dos veces, la flota no lo conoce o no está activo.

Un tramo de tendido dice su **sistema** (`system`: `FLEXIBLE`, `TRAMWAY`, `RIGID`, `FEEDER` o `RETURN`; sin él en el
alta, `FLEXIBLE`), y una actividad de tendido, a cuáles aplica (`wireSystems`). El `PATCH` de un tramo lo cambia
mientras no tenga nada registrado. La tira y el mapa de una vía dan a cada tramo solo las actividades de su sistema;
en el mapa cada poste dice si es un soporte de rígida (`rigid`) y cada vano de qué catenaria es (`system`).

`GET /progress` da además el avance **fase a fase** (`stages [{stage, ratio, plannedRatio, status, activities}]`, en el
orden de la obra): las actividades de cada fase con algo que hacer, ponderadas por su peso como el total, con lo
previsto y su estado solo de las que tienen objetivo. Cada actividad del resumen dice su `stage`, que es con lo que
el panel las agrupa.

`GET /progress/dashboard` es el **panel de producción**, ya calculado (`docs/02-domain-model.md`, *El panel*). Todo es
opcional: sin `executionPackageId` ni `trackId`, toda la obra; sin `from` ni `to`, de su primer día al último. Trae el
avance frente a lo previsto (`progress {ratio, plannedRatio, gap, status}`), el ritmo (`pace {ratioPerMonth, days,
expectedEnd}`, nulo sin partes), `plannedEnd`, la curva (`curve [{date, ratio, plannedRatio}]`: la víspera, cada fin de
mes, hoy y el último día; `ratio` es nulo en lo que no ha pasado), el avance por fase, por paquete y por vía (lo que no
es de ninguna vía, con `trackId` nulo), cada actividad con lo hecho y lo previsto cada mes, cuántas hay en cada
situación, los partes del periodo por estado y lo trabajado por cada equipo. Un fin anterior al inicio, un periodo de
más de diez años o un `format` desconocido son 400 `VAL-001`. Con `format=xlsx` o `pdf` la respuesta es el fichero,
como adjunto (`production-dashboard-<desde>-<hasta>-<paquete>-<vía>`).

Una actividad se nombra por su `code`, que no cambia; lo demás, por su `id`.

`GET /tracks/{trackId}/map` es el **mapa de producción** de una vía, ya calculado para que las dos aplicaciones
solo dibujen (`TrackMapResponse`):

- `poles`: sus postes en el orden físico. El poste `i` de la lista está en la posición `i` de un eje a distancia
  uniforme. Cada uno lleva `parts`, una entrada por fase que le aplica (`FOUNDATION`, `POLE` y, si tiene ménsulas,
  `CANTILEVER`, que suma las de todas) con `state` (`DONE`, `IN_PROGRESS`, `PENDING`), cuántas actividades le
  aplican (`total`), cuántas cuentan (`done`), cuántas están en un borrador (`draft`) y los nombres de las que
  faltan (`pending`); `anchorage` dice si en él se ancla la catenaria y `portal`, si lleva pórtico.
- `spans`: el vano entre el poste `index` y el siguiente, con su longitud y el `state` del tendido de los cantones
  que lo cubren (`wireRuns`, sus códigos); `state: null` es que todavía no hay cantón dado de alta ahí.
- `devices`: seccionadores y aisladores, cada uno con su `position` sobre el eje (un seccionador en un poste, la
  de su poste, `poleId`) y su `part`.
- `wireRuns`: sus cantones, con `startPosition` y `endPosition` sobre el eje, su `lane` (dos que se solapan van en
  carriles distintos), su `ratio` ponderado y, por actividad de tendido, los metros que cuentan, los de un
  borrador y su fracción.
- `stages`: el avance ponderado de cada fase con algo que hacer en la vía, y `ratio`, el de la vía, el mismo
  que da su tira.

Una línea sobre un cantón puede decir **entre qué KP se tendió** (`fromKp`, `toKp`: los dos o ninguno, distintos y
dentro del cantón; fuera es el 409 `PRG-001`). Con ellos y sin `quantity`, los metros son su distancia. El mapa
sabe entonces qué vanos están tendidos: uno lo está si lo tendido lo cubre entero en todas las actividades de
tendido, está empezado si algo lo pisa, y pendiente si no. **Lo que no dice dónde** (una línea de antes, o sin
tramo) **se supone tendido desde el inicio del cantón**, llenando lo que los tramos dichos de esa actividad dejan
libre: es lo único que se supone. Un cantón entero hecho deja todos sus vanos hechos, diga o no dónde.

Cada cantón trae `segments`, por dónde va lo suyo (`{fromKp, toKp, startPosition, endPosition, state, assumed}`,
en orden de kp): un trozo está `DONE` si todas las actividades de tendido lo tienen contado e `IN_PROGRESS` si
solo algunas o si está en un borrador; lo que no tiene nada no sale, y `assumed` dice que algo de lo suyo se
registró sin tramo. La banda del cantón se pinta con ellos, no rellenándola desde el inicio por su `ratio`.

Cada poste trae además `cantileverParts`, sus ménsulas una a una (`{id, code, enabled, part}`): un poste de
seccionamiento lleva dos y uno de aguja hasta tres, y cada una se dibuja con lo suyo.

Lo de un borrador marca como empezada (`IN_PROGRESS`) la parte de un poste, un equipo y un cantón, que dicen
aparte cuánto es (`draft`); el `state` de una fase (`stages`) sale del avance que cuenta, así que un borrador no la
empieza. Una ménsula cuyo poste no se dibuja (retirado sin nada registrado, o de otra vía) cuenta en su fase y no
tiene dónde pintarse. Sin postes con kp no hay eje: los cantones llegan sin posición y solo se listan.

Un elemento o un cantón retirado solo sale si se llegó a registrar algo sobre él. El mapa se arma con cuatro
lecturas, tenga la vía los postes que tenga.

`POST /daily-reports/{id}/entries` registra una actividad sobre varios elementos de una vez
(`{"activityCode", "elementIds": [...]}`) o unos metros sobre un cantón (`{"activityCode", "wireRunId",
"quantity"}`), y responde 201 con las líneas creadas; cada una puede traer un `warning`.

`POST /progress/markings` **pone avance a mano**, sin parte, para lo que ya estaba hecho antes de la aplicación
(`02-domain-model.md`, *Avance puesto a mano*):

```json
{"executionPackageId": 4, "trackIds": [7, 8], "activityCodes": ["FOUNDATION_CONCRETE", "POLE_ERECTION"], "notes": "…"}
{"executionPackageId": 4, "trackIds": [7], "activityCodes": ["POLE_ERECTION"], "elementIds": ["…"]}
{"executionPackageId": 4, "trackIds": [7], "activityCodes": ["MESSENGER_STRINGING"], "wireRunIds": ["…"], "fromKp": 68000, "toKp": 68640.5}
```

Sin `trackIds`, todo el paquete; sin nada elegido, todo lo que falte. Responde 200 con `{markingId, lines: [{activityCode,
activityName, unit, changed, alreadyDone, draft}]}`: lo que se marcó, lo que ya contaba y lo que está en un borrador, que
no se toca; `markingId` es nulo si no había nada que marcar. `POST /progress/markings/clear` lleva el mismo cuerpo, con
`elementIds` o `wireRunIds` obligatorios y sin tramo, y quita solo lo puesto a mano. `GET /progress/markings/status` da por
actividad `total`, `done`, `draft`, `manual` (de lo que cuenta, lo puesto a mano), `pending` (lo que marcaría el 100 %) y
`ratio`, y las vías sin cantones (`tracksWithoutWireRuns`). En la tira de una vía, una celda puesta a mano es `DONE` sin
parte y con su `markingId`, y los metros de un cantón dicen cuántos son a mano (`manual`).

`POST /daily-reports/{id}/materials` apunta en un borrador el material gastado (`{"materialId", "warehouseId",
"quantity", "notes"}`, con los ids de `mto-stock`) y responde 201 con la línea, que trae la copia del
material (`materialCode`, `materialName`, `unitOfMeasure`) y su `stockStatus`: `PENDING` hasta que el parte
se envía. `POST .../submit` pide entonces la salida de cada línea y devuelve el parte con cómo fue cada una:
`SYNCED`, `FAILED` (se pidió y el almacén no contestó: pudo salir) o `REJECTED` (dijo que no; `stockErrorCode` y `stockError` traen
su código y su motivo, por ejemplo `STK-001` sin existencias). El envío nunca falla por su material, ni lo
espera más de 10 s (`app.stock.sync.deadline`): la línea sin contestar para entonces vuelve `FAILED`, las que no
se llegaron a pedir (también la que espera a que el almacén tenga el proyecto del paquete), `PENDING`, y unas
y otras se reintentan solas cada 5 minutos; una `FAILED`, también si su parte volvió a borrador.
`POST .../materials/{lineId}/sync` vuelve a pedir la salida de una línea de un parte enviado o aprobado y
responde siempre 200 con la línea. Una línea cuyo material ya salió, o cuya salida se quedó sin respuesta, no se quita (409 `RPT-001`), ni se
borra el borrador que la lleva.

## Rutas y permisos

| Ruta | Verbo | Permiso |
|---|---|---|
| cualquiera bajo la API | `GET`, `HEAD` | `production-read` |
| `/daily-reports`, `/daily-reports/**` | `POST`, `PUT`, `PATCH` | `production-write` |
| `/daily-reports/{id}/approve`, `/reject` | `POST` | `production-supervise` **y** `production-write` |
| `/wire-runs/**`, `/activities/**`, `/targets/**`, `/progress/markings/**` | `POST`, `PUT`, `PATCH` | `production-supervise` **y** `production-write` |
| `/daily-reports/{id}/entries/{entryId}`, `/daily-reports/{id}/materials/{lineId}` | `DELETE` | `production-write`: quitar una línea es corregir lo que se acaba de registrar |
| cualquier otra bajo la API | `DELETE` | `production-delete` |
| cualquier otra escritura | | denegada: un recurso nuevo declara su permiso o no existe |
| `/actuator/**` | `GET` | `ops-metrics` (salvo `health` e `info`, abiertos) |
| `/actuator/**` | `POST`, `DELETE` | `ops-write` |

## Errores

Todos con la misma forma, la de `mto-resources` y `mto-maintenance`, que las dos aplicaciones web ya leen:

```json
{"timestamp": "…", "status": 409, "error": "Conflict", "message": "…", "path": "…", "method": "POST",
 "errorCode": "PRG-001", "correlationId": "…", "validationErrors": [{"field": "…", "message": "…"}]}
```

| Código | Estado | Qué es |
|---|---|---|
| `RPT-001` | 409 | El estado del parte no admite el cambio, o ya hay uno de ese equipo, fecha y turno |
| `PRG-001` | 409 | El elemento ya tiene hecha esa actividad (en un parte, que dice cuál, o puesta a mano), una marca ya estaba deshecha, los metros pasan de la longitud del cantón, o la longitud de un cantón baja de lo ya registrado sobre él |
| `SCP-403` | 403 | El parte es de un equipo fuera del ámbito de quien escribe |
| `CON-001` | 409 | Versión vieja: otra persona guardó antes |
| `IDEM-001` | 409 | La misma `Idempotency-Key` ya se usó con otra petición. No se escribe nada |
| `VAL-001` | 400 | Petición no válida |
| `APP-503` | 503 | La base no dio una conexión a tiempo (10 s); transitorio, con `Retry-After` |
| `<AGR>-404` | 404 | No existe: `RPT` (parte), `PRG` (línea), `WRN` (cantón), `WAC` (actividad), `TGT` (objetivo), `ELM` (elemento), `PTM` (equipo), `PMK` (marca a mano). Prefijos propios, que no repiten los de otros servicios (`ACT-404` es de `mto-notification`, `TEA-*` y `MAT-*` de `mto-maintenance`) |
| `WRN-409` | 409 | Ya hay un cantón con ese código en esa vía |

## Escrituras idempotentes

`POST /daily-reports`, `POST /daily-reports/{id}/entries` y `POST /daily-reports/{id}/materials` admiten la
cabecera opcional `Idempotency-Key` (de 1 a 255 caracteres ASCII visibles, que elige el cliente). Es para
quien escribe desde la obra (`mto-mobile`), que puede quedarse sin respuesta y no saber si se aplicó: sin
ella, un reintento duplicaría los metros de un cantón o una línea de material.

- Un reintento con **la misma clave y el mismo cuerpo** no escribe nada y responde con lo que creó la
  primera petición, **tal como está ahora** y sin volver a comprobar ninguna regla: el parte, las líneas de
  avance que sigan en él (sin su `warning`, que fue de la primera respuesta) o la línea de material. Lo
  que se borró después es su 404.
- La misma clave con **otro cuerpo** (u otro parte) es 409 `IDEM-001`.
- Una escritura rechazada no gasta su clave: el reintento corre como una petición nueva.
- La clave es de quien la manda (el usuario del token) y de la operación, y se olvida 30 días después de
  su primer uso (`app.idempotency.retention`): pasado ese plazo, un reintento es una petición nueva.
- Sin la cabecera, nada cambia. Las demás escrituras de un parte no la necesitan: las listas enteras
  (`PUT /people`, `PUT /vehicles`) se pueden repetir, un `PATCH` lleva su `version`, y enviar un parte ya
  enviado es su 409 `RPT-001`.

## Paginación

`PageResponse<T>{content, page{number, size, totalElements, totalPages, first, last}}`, con el `Pageable`
de Spring por parámetros (`page`, `size`, `sort=campo,asc`). Un `sort` desconocido es 400.

## Modificar

`PATCH` con `application/merge-patch+json` y la `version` leída: lo cambiado viaja con su valor, lo vaciado
a `null` y lo demás no viaja; una versión vieja es 409 `CON-001`.
