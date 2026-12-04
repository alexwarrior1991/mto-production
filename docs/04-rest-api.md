# API REST

Base `/api/v1/production`; detrás del gateway, `/api/production`. Swagger en `/swagger-ui.html` (`dev`).

> Estado: las rutas y sus permisos están fijados en la cadena de seguridad (`SecurityConfiguration`,
> `ApiAuthorizationRulesTest`); los controladores llegan con las fases 1 y 2.

## Rutas y permisos

| Ruta | Verbo | Permiso |
|---|---|---|
| cualquiera bajo la API | `GET`, `HEAD` | `production-read` |
| `/daily-reports`, `/daily-reports/**` | `POST`, `PUT`, `PATCH` | `production-write` |
| `/daily-reports/{id}/approve`, `/reject` | `POST` | `production-supervise` **y** `production-write` |
| `/wire-runs/**`, `/activities/**`, `/targets/**` | `POST`, `PUT`, `PATCH` | `production-supervise` **y** `production-write` |
| cualquiera bajo la API | `DELETE` | `production-delete` |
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
| `PRG-001` | 409 | El elemento ya tiene hecha esa actividad, o los metros pasan de la longitud del cantón |
| `SCP-403` | 403 | El parte es de un equipo fuera del ámbito de quien escribe |
| `CON-001` | 409 | Versión vieja: otra persona guardó antes |
| `VAL-001` | 400 | Petición no válida |
| `<AGR>-404` | 404 | No existe (`RPT`, `WRN`, `ACT`, `TGT`, `ELM`, `TEA`) |
| `<AGR>-409` | 409 | Código repetido |

## Paginación

`PageResponse<T>{content, page{number, size, totalElements, totalPages, first, last}}`, con el `Pageable`
de Spring por parámetros (`page`, `size`, `sort=campo,asc`). Un `sort` desconocido es 400.

## Modificar

`PATCH` con `application/merge-patch+json` y la `version` leída: lo cambiado viaja con su valor, lo vaciado
a `null` y lo demás no viaja; una versión vieja es 409 `CON-001`.
