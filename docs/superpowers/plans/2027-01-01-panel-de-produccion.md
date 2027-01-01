# Panel de producción: plan

**Spec:** `docs/superpowers/specs/2027-01-01-panel-de-produccion-design.md`

Rama `claude/bold-knuth-kmrlp0` en los tres repositorios. Cada tarea lleva sus pruebas y su documentación.

- [x] **1. Las cuentas** (`domain/model`): `WeightedAverage` (las dos copias privadas de hoy pasan a ella),
  `WorkPace`, `WorkPeriod` y `ActivitySituation`. Pruebas en `DomainModelTest`.
- [x] **2. Una sola cuenta del avance** (`service/impl`): `WorkProgress` y `ActivityWork`, leídos por `WorkReader`;
  `ProgressServiceImpl` pasa a usarlos sin cambiar lo que responde. Las pruebas de siempre, en verde.
- [x] **3. Los nombres** (`V18`): `infrastructure_name`, `InfrastructureNameRepository` y los manejadores de
  `execution-package` y `track`.
- [x] **4. El panel**: `ProductionDashboardRepository`, `ProductionDashboardAssembler`, `ProductionDashboardService` y
  `GET /progress/dashboard`. Pruebas contra PostgreSQL.
- [x] **5. PDF y Excel**: las piezas de exportación de `mto-maintenance`, sin las de vías, más la curva y las barras de
  avance; `?format=xlsx|pdf`.
- [x] **6. mto-frontend** y **7. mto-backoffice**: la pantalla, a la par.

**Lo que es fácil que falle**

- Un paquete sin objetivos, o sin nada hecho: sin curva prevista, sin ritmo y sin dividir por cero.
- Avance solo puesto a mano: la curva empieza donde está y el ritmo es nulo, no infinito.
- Un periodo que acaba antes de hoy, o que empieza después: el avance es el de su último día.
- Un objetivo con una fecha mal escrita (2206): la curva tiene un tope de años.
- Un parte rechazado o en borrador: no cuenta en el avance, y sí en los partes por estado.
