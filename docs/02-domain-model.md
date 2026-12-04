# Modelo de dominio

> Estado: todo lo de este documento está hecho (fases 1 y 2), salvo las líneas de material del parte, que
> llegan con la fase 4 (`05-development-roadmap.md`).

## Elemento (`work_element`)

Lo que hay que construir, tal como lo dice `mto-configuration`: un `PROFILE` (un poste en una vía), una
`CANTILEVER` (una ménsula de un perfil), un `DISCONNECTOR` o un `SECTION_INSULATOR`. Es una foto: solo la
escriben los manejadores de datos maestros, con SQL nativo y la marca de secuencia dentro de la sentencia.
De un perfil se guarda lo que decide qué actividades le aplican: si tiene cimentación, anclaje y pórtico.

Un elemento borrado en el origen se desactiva y deja de contar en el total; lo ya registrado sobre él no
se borra. Una vía borrada desactiva todo lo suyo de una vez.

Lo que cada tipo sabe y de dónde lo saca:

| Tipo | Código | Vía, kp y orden | Paquete (EP) |
|---|---|---|---|
| `PROFILE` | su `profileId` | los suyos | el de su vía, en su evento |
| `CANTILEVER` | el tipo de ménsula (`#id` mientras solo se ha visto listada en su perfil) | los de su perfil, que se los propaga | el de su perfil |
| `DISCONNECTOR` | su nombre | los del poste, salvo que traiga los suyos | el de su vía, que dicen los perfiles |
| `SECTION_INSULATOR` | su nombre | los suyos | el de su vía, que dicen los perfiles |

A qué paquete pertenece una vía lo dicen sus perfiles (la vista `track_execution_package`): un cantón, un
seccionador sin poste y un aislador solo saben su vía.

## Actividad (`work_activity`)

El catálogo de `00-project-overview.md`. Cada una dice sobre qué se mide (`scope`), a qué elementos aplica
(`applicability`), su orden y su peso en el avance total. Su `code` no cambia nunca.

## Cantón (`wire_run`)

El tramo de hilo entre dos anclajes de una vía: `code`, vía, kp inicial y final y longitud. Sobre él se
miden en metros el tendido, el pendolado, la regulación y la verificación, con parciales. Sin longitud
dicha vale la distancia entre sus dos kp; el hilo real la corrige. Su código es único en su vía.

`GET /wire-runs/proposals?trackId=` propone los de una vía (`WireRunPlanner`): uno entre cada dos perfiles
con anclaje consecutivos, en el orden físico de la vía, numerados `C-01`, `C-02`... Con `anchorageCode`
solo cuentan los perfiles cuyos códigos de anclaje lo contienen (por ejemplo `AnMC`, para dejar fuera los
anclajes de feeder). No guarda nada: se revisan y se dan de alta. La longitud de diseño de cada cantón no
está en ningún servicio.

## Parte diario (`daily_report`)

Lo que hizo un equipo en una fecha y un turno: quién trabajó y cuántas horas (una copia de la dotación del
equipo ese día, editable), sus líneas de avance (actividad + elemento o cantón + cantidad) y sus líneas de
material. `DRAFT → SUBMITTED → APPROVED`; rechazar lo devuelve a `DRAFT` con su motivo.

Reglas:

- Un parte por equipo, fecha y turno (409 `RPT-001`). El equipo tiene que estar activo y trabajar en ese
  paquete.
- Nace con la dotación del equipo (jefe y linemen) a 8 horas cada uno. `PUT /people` sustituye la lista
  entera: se quita al ausente, se ajustan las horas y se añade un refuerzo de otro equipo de construcción.
- Una línea es una actividad sobre un elemento (cantidad 1; varias de una vez con `elementIds`) o unos metros
  sobre un cantón. Solo se registra lo que aplica (hormigonar un perfil sin cimentación es 400), sobre algo
  activo y del paquete del parte.
- Un elemento se hace **una vez** por actividad, en cualquier parte y en cualquier estado (409 `PRG-001`,
  que dice en qué parte está). Quitar la línea lo deja libre.
- Los metros de una actividad sobre un cantón, sumando todos los partes, no pasan de su longitud (409
  `PRG-001`); cada actividad lleva su cuenta.
- Registrar una actividad sin la anterior (la última de las que van antes, se miden sobre lo mismo y le
  aplican) **avisa**, no bloquea: la línea se guarda y su respuesta trae `warning`.
- Solo un borrador se edita. Se envía si tiene alguna línea o dice en sus incidencias por qué no se trabajó.
  Rechazar uno enviado lo devuelve a borrador con el motivo, y deja de contar hasta que se envíe otra vez.
  Uno aprobado ya no cambia.
- Cambiar las personas o las líneas de un parte sube su `version`.

### Material (`material_usage`)

El material gastado en un parte: un material de un almacén de `mto-stock`, por sus ids, y cuánto. Sin
reservas: se apunta lo que se gastó.

- Se apunta y se quita en un borrador. La línea guarda una copia del código, el nombre y la unidad del
  material, pedida al almacén al apuntarla; si no contesta, se apunta sin ella.
- **Nada sale del almacén hasta que el parte se envía.** Entonces cada línea es una salida de `mto-stock`
  contra el proyecto del paquete (`EP-<id>`; sin proyecto allí, sale sin él), con el código del parte como
  referencia externa y **la propia línea como clave de idempotencia**
  (`mto-production:material-usage:<id>`): repetirla, o pedirla dos veces a la vez, no saca el material dos
  veces. El proyecto se guarda en la línea en cuanto se encuentra, para que el cuerpo sea el mismo en cada
  reintento.
- **El almacén nunca falla el parte.** Las salidas se piden después de confirmar el envío, fuera de su
  transacción: si `mto-stock` no contesta la línea queda `FAILED`, y si dice que no, `REJECTED` con su código
  y su motivo. Se reintenta con `sync`, dentro del ámbito de quien escribe. Con `app.stock.enabled=false`
  las líneas se quedan `PENDING`.
- Lo que ya salió (`SYNCED`) no cambia ni se quita, tampoco en un parte devuelto a borrador: el material
  salió del almacén. Al volver a enviarlo solo se piden las líneas que faltan.

## Avance

No se guarda: se calcula (`ProgressQueryRepository`). Cuenta lo de partes **enviados y aprobados**.

- Por actividad: `total` es cuántos elementos activos de su tipo le aplican (o los metros de los cantones
  activos) y `done`, cuántos tienen su línea (o los metros registrados). `ratio = done / total`, de 0 a 1.
- El total pondera cada actividad por su peso: `Σ(peso × ratio) / Σ(peso)`, contando solo las que tienen algo
  que hacer.
- Lo previsto (`activity_target`: inicio y fin de una actividad en un paquete) es lineal: a una fecha, los
  días transcurridos sobre los días del plazo. Una actividad va `AHEAD`, `ON_TRACK` o `BEHIND` según lo real
  menos lo previsto, con una tolerancia de dos puntos; sin objetivo, no se compara.
- La tira de una vía (`GET /tracks/{id}/progress`) trae cada elemento en el orden físico (cada ménsula y cada
  seccionador detrás de su poste) con una celda por actividad que le aplica: `DONE`, `DRAFT` (registrada en
  un borrador, aún no cuenta) o `PENDING`; y cada cantón con los metros hechos y en borrador de cada
  actividad. Un elemento retirado en el origen solo sale si tiene algo registrado.
- El rendimiento (`GET /progress/teams`) es lo que hizo cada equipo de cada actividad entre dos fechas: la
  cantidad, en cuántos días y con cuántas horas de persona.

## Hitos

Una actividad que llega al 100 % en una vía o en un paquete es un hito. Se miran al enviar un parte, solo
para las actividades y las vías que toca. La fila de `progress_milestone` hace que el evento
`milestone.reached` se publique **una vez**; un hito alcanzado no se retira si después aparece más que
hacer.

## Equipos y ámbito

Los equipos son los de disciplina `CONSTRUCTION` de `mto-resources`; los de mantenimiento se ignoran.

Tener `production-write` no basta para escribir el parte de cualquier equipo (`ProductionScope`): quien
figura, por su nombre de usuario y sin distinguir mayúsculas, en algún equipo de construcción activo (como
jefe, supervisor, jefe de supervisores o lineman) solo escribe los partes de sus equipos; fuera es 403
`SCP-403`. Quien no figura en ninguno, quien lleva `production-supervise` y todo con
`app.scope.enabled=false` no tienen límite. Leer nunca se limita.
