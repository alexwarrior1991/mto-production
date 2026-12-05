# API REST

Base `/api/v1/production`; detrás del gateway, `/api/production`. Swagger en `/swagger-ui.html` (`dev`).

> Estado: todo lo de este documento está hecho, salvo las líneas de material de un parte
> (`/daily-reports/{id}/materials`), que llegan con la fase 4.

## Recursos

| Recurso | Rutas |
|---|---|
| Elementos | `GET /elements` (paginado: `search`, `type`, `trackId`, `executionPackageId`, `enabled`; por defecto en el orden físico de su vía), `GET /elements/{id}` |
| Equipos | `GET /teams` (la lista entera: `active`, `executionPackageId`), `GET /teams/{id}` |
| Actividades | `GET /activities` (el catálogo entero, en su orden), `GET /activities/{code}`, `PATCH /activities/{code}` (nombre, orden, peso, activa), `GET /activities/{code}/revisions` |
| Cantones | `GET /wire-runs` (paginado: `search`, `trackId`, `enabled`), `GET /wire-runs/{id}`, `POST /wire-runs`, `PATCH /wire-runs/{id}`, `DELETE /wire-runs/{id}`, `GET /wire-runs/proposals?trackId=&anchorageCode=`, `GET /wire-runs/{id}/revisions` |

| Partes | `GET /daily-reports` (paginado: `search`, `teamId`, `executionPackageId`, `status`, `shift`, `from`, `to`), `GET /daily-reports/{id}`, `POST /daily-reports`, `PATCH /daily-reports/{id}`, `DELETE /daily-reports/{id}`, `PUT /daily-reports/{id}/people`, `POST /daily-reports/{id}/entries`, `DELETE /daily-reports/{id}/entries/{entryId}`, `POST /daily-reports/{id}/materials`, `DELETE /daily-reports/{id}/materials/{lineId}`, `POST /daily-reports/{id}/materials/{lineId}/sync`, `POST .../submit`, `POST .../approve`, `POST .../reject`, `GET .../revisions` |
| Avance | `GET /progress?executionPackageId=`, `GET /progress/tracks`, `GET /progress/teams?from=&to=`, `GET /tracks/{trackId}/progress` |
| Objetivos | `GET /targets?executionPackageId=`, `PUT /targets/{executionPackageId}/{activityCode}`, `DELETE /targets/{executionPackageId}/{activityCode}` |

Una actividad se nombra por su `code`, que no cambia; lo demás, por su `id`.

`POST /daily-reports/{id}/entries` registra una actividad sobre varios elementos de una vez
(`{"activityCode", "elementIds": [...]}`) o unos metros sobre un cantón (`{"activityCode", "wireRunId",
"quantity"}`), y responde 201 con las líneas creadas; cada una puede traer un `warning`.

`POST /daily-reports/{id}/materials` apunta en un borrador el material gastado (`{"materialId", "warehouseId",
"quantity", "notes"}`, con los ids de `mto-stock`) y responde 201 con la línea, que trae la copia del
material (`materialCode`, `materialName`, `unitOfMeasure`) y su `stockStatus`: `PENDING` hasta que el parte
se envía. `POST .../submit` pide entonces la salida de cada línea y devuelve el parte con cómo fue cada una:
`SYNCED`, `FAILED` (el almacén no contestó) o `REJECTED` (dijo que no; `stockErrorCode` y `stockError` traen
su código y su motivo, por ejemplo `STK-001` sin existencias). El envío nunca falla por su material.
`POST .../materials/{lineId}/sync` vuelve a pedir la salida de una línea de un parte enviado o aprobado y
responde siempre 200 con la línea. Una línea cuyo material ya salió, o cuya salida se quedó sin respuesta, no se quita (409 `RPT-001`), ni se
borra el borrador que la lleva.

## Rutas y permisos

| Ruta | Verbo | Permiso |
|---|---|---|
| cualquiera bajo la API | `GET`, `HEAD` | `production-read` |
| `/daily-reports`, `/daily-reports/**` | `POST`, `PUT`, `PATCH` | `production-write` |
| `/daily-reports/{id}/approve`, `/reject` | `POST` | `production-supervise` **y** `production-write` |
| `/wire-runs/**`, `/activities/**`, `/targets/**` | `POST`, `PUT`, `PATCH` | `production-supervise` **y** `production-write` |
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
| `PRG-001` | 409 | El elemento ya tiene hecha esa actividad, los metros pasan de la longitud del cantón, o la longitud de un cantón baja de lo ya registrado sobre él |
| `SCP-403` | 403 | El parte es de un equipo fuera del ámbito de quien escribe |
| `CON-001` | 409 | Versión vieja: otra persona guardó antes |
| `VAL-001` | 400 | Petición no válida |
| `<AGR>-404` | 404 | No existe: `RPT` (parte), `PRG` (línea), `WRN` (cantón), `WAC` (actividad), `TGT` (objetivo), `ELM` (elemento), `PTM` (equipo). Prefijos propios, que no repiten los de otros servicios (`ACT-404` es de `mto-notification`, `TEA-*` y `MAT-*` de `mto-maintenance`) |
| `WRN-409` | 409 | Ya hay un cantón con ese código en esa vía |

## Paginación

`PageResponse<T>{content, page{number, size, totalElements, totalPages, first, last}}`, con el `Pageable`
de Spring por parámetros (`page`, `size`, `sort=campo,asc`). Un `sort` desconocido es 400.

## Modificar

`PATCH` con `application/merge-patch+json` y la `version` leída: lo cambiado viaja con su valor, lo vaciado
a `null` y lo demás no viaja; una versión vieja es 409 `CON-001`.
