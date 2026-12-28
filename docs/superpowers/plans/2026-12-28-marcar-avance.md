# Marcar avance: plan

**Goal:** poner a mano el avance de lo que ya estaba hecho, sin parte diario, desde las dos aplicaciones.

**Architecture:** una línea de `progress_entry` es de un parte o de una marca a mano (`progress_marking`). Las marcas
se escriben con SQL nativo (`insert ... select ... on conflict do nothing`) sobre lo que aplica y falta; las
consultas de avance las cuentan. Las pantallas solo pintan y piden.

**Spec:** `docs/superpowers/specs/2026-12-28-marcar-avance-design.md`

## Global Constraints

- `V17`; `progress_entry.report_id` pasa a admitir nulo, con `CHECK ((report_id IS NULL) <> (marking_id IS NULL))`.
- Escribir pide `production-supervise` **y** `production-write`.
- A qué aplica una actividad sigue diciéndose solo en `WorkElement.admits` y `APPLIES`.
- Las claves de las respuestas de siempre solo se añaden.

## API (bajo `/api/v1/production`)

| Ruta | Qué hace |
|---|---|
| `GET /progress/markings/status?executionPackageId=&trackId=&trackId=` | Por actividad: `total`, `done`, `draft`, `manual`, `pending`, `ratio`; y `tracksWithoutWireRuns` |
| `POST /progress/markings` | Marca lo que falta de `activityCodes` en `trackIds` (vacío, todo el paquete) o solo en `elementIds` / `wireRunIds` (y entre `fromKp` y `toKp`) |
| `POST /progress/markings/clear` | Desmarca lo puesto a mano en esos `elementIds` / `wireRunIds` |
| `GET /progress/markings?executionPackageId=` | Lo marcado, lo más reciente primero, paginado |
| `POST /progress/markings/{id}/undo` | Deshace una marca entera; ya deshecha, 409 `PRG-001` |
| `POST /wire-runs/proposals` | Da de alta los cantones propuestos de unas vías sin cantones; los que traen aviso se devuelven sin crear |

Un poste en `elementIds` vale también para sus ménsulas y sus seccionadores. Con alguna selección, cada actividad
tiene que tener la suya (400 si no): así una de tendido nunca marca la vía entera por descuido.

## Review Focus

- Un parte registra lo mismo a la vez que se marca al 100 %: ni error ni doble cuenta.
- Un cantón con metros en un borrador: se marca lo que queda, sin pasar de su longitud.
- Un cantón cuya longitud dicha no es la distancia entre sus KP: marcado por mitades llega al 100 %.
- Deshacer una marca que llegó al 100 %: el siguiente parte que lo complete sí avisa.
- Pulsar dos veces «Al 100 %»: la segunda no marca nada ni deja una marca vacía.

## Tareas

- [x] 1. `mto-production`: `V17`, las consultas que cuentan lo puesto a mano, y sus casos en `BusinessLayerTest`
- [x] 2. `mto-production`: `WireRunFill` (qué trozos faltan de un cantón) en `domain/model`, con `DomainModelTest`
- [x] 3. `mto-production`: `ProgressMarkingRepository`, `ProgressMarkingService`, los hitos callados, los cantones
      desde su propuesta, `ProgressMarkingController`, la seguridad y sus tests
- [x] 4. `mto-production`: documentación (`docs/02`, `03`, `04`, `05`, `07`, `CLAUDE.md`)
- [x] 5. `mto-frontend`: `api/production/markings.js`, `MarkProgressPage` y sus tests; la tira y el mapa con lo
      puesto a mano; `CLAUDE.md`
- [x] 6. `mto-backoffice`: `ProgressMarkingClient`, `MarkProgressView` y sus tests, a la par; `CLAUDE.md`
