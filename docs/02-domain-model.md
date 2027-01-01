# Modelo de dominio

> Estado: todo lo de este documento está hecho (fases 1 y 2), salvo las líneas de material del parte, que
> llegan con la fase 4 (`05-development-roadmap.md`).

## Elemento (`work_element`)

Lo que hay que construir, tal como lo dice `mto-configuration`: un `PROFILE` (un poste en una vía), una
`CANTILEVER` (una ménsula de un perfil), un `DISCONNECTOR` o un `SECTION_INSULATOR`. Es una foto: solo la
escriben los manejadores de datos maestros, con SQL nativo y la marca de secuencia dentro de la sentencia.
De un perfil se guarda lo que decide qué actividades le aplican: si tiene cimentación, anclaje y pórtico.

Un elemento borrado en el origen se desactiva y deja de contar en el total; lo ya registrado sobre él no
se borra. Una vía borrada desactiva todo lo suyo de una vez. El borrado de un elemento que nunca llegó deja
su lápida (una fila desactivada con `#id` por código y su marca de secuencia): un alta más vieja que llegue
después, por ejemplo reprocesada desde la DLQ, no lo da de alta.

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

Cada una es además de una **fase** (`stage`, `V9`), que es lo que el mapa de producción pinta con ella y que
tampoco cambia: `FOUNDATION` (el replanteo y los macizos), `POLE` (izado, pórtico, vestido, equipos de
compensación, puesta a tierra), `CANTILEVER`, `WIRING` (lo que se mide sobre un cantón) y `EQUIPMENT`
(seccionadores y aisladores). Va ligada a sobre qué se mide (un `CHECK`): una de perfil es de cimentación o de
poste; las demás, de la fase de su `scope`.

Está contrastado con las instrucciones de ejecución del montaje (`PAC/IE/001` a `037`, en el repositorio
`mto-ocs-documentation`): replanteo (001), excavación (002), hormigonado (003), postes (004), feeder y retorno
(005), equipos de compensación (006), ménsulas en taller (007 y 008), ménsulas en el poste (009), tendido de
sustentador e hilo de contacto (010), péndolas (011), aisladores de sección (016), puestas a tierra (017),
repaso de ménsulas (036) y repaso de la catenaria (037). Las instrucciones que son parte de otra (bulones de
medición, conexiones, punto fijo, soldaduras, manguitos) o de otras instalaciones (calefacción de agujas,
luminarias de túnel, centros de transformación) no tienen actividad propia.

A qué perfiles aplica una actividad de perfil:

| `applicability` | Aplica a | Cómo se sabe |
|---|---|---|
| `ALL` | todos | |
| `WITH_FOUNDATION` | los que tienen cimentación (no los de túnel ni los fijados a un muro) | `foundation` del perfil |
| `WITH_ANCHORAGE` | los que tienen **macizo de anclaje** | `anchorageFoundation` del perfil. Un seccionamiento (`IO`) o un anclaje de retorno figuran entre sus anclajes y no llevan macizo |
| `WITH_PORTAL` | los que llevan pórtico | `portal` del perfil |
| `WITH_TENSIONING` | donde **se ancla la catenaria**: equipo de compensación o punto fijo | sus códigos de anclaje: uno que empiece por `CP` o `FP`, o un `AnCW` (`WireRunPlanner.isCatenaryTermination`, y la misma regla en SQL) |
| `CONVENTIONAL` | un apoyo con poste y ménsula: todo menos un soporte de catenaria rígida. Lo llevan el izado y el vestido de poste y las tres actividades de ménsula | `work_element.rigid` es falso |
| `RIGID` | un **soporte de catenaria rígida**, fijado al techo del túnel: su montaje (`RIGID_SUPPORT`) | `work_element.rigid`, que sale del tipo de soporte que publica `mto-configuration` (`supportType.code` empieza por `OCR`); la ménsula de un soporte de rígida lo hereda |

## Cantón (`wire_run`)

El tramo de hilo entre dos anclajes de una vía: `code`, vía, kp inicial y final y longitud. Sobre él se
miden en metros el tendido, el pendolado, la regulación y la verificación, con parciales. Sin longitud
dicha vale la distancia entre sus dos kp; el hilo real la corrige. Su código es único en su vía.

`GET /wire-runs/proposals?trackId=` propone los de una vía (`WireRunPlanner`), siguiendo el diseño del OCS
(*System Description*, 7.6.1 y 7.9) y lo que se ve en los perfiles reales:

- **Delimitan un cantón los anclajes de sustentador e hilo de contacto**: compensados con contrapesos o con
  Tensorex (`CP+AnMC`, `CP/TX-P`, `CP/Tunnel`...), a punto fijo (`FP+AnMC`, `FP/Tunnel`) o solo de hilo de
  contacto (`An1CW`). Los de feeder y de retorno (`AnFW`, `AnRW`) y los seccionamientos (`IO`) no.
- **Dos cantones consecutivos se solapan**: el que empieza se ancla unos vanos antes de donde se ancla el que
  acaba. Los anclajes vienen así de dos en dos, a unos 150 m; a menos de 300 m son el mismo solape, y el cantón
  va del primero de una pareja al segundo de la siguiente.
- **Un cantón no pasa de 1.400 m** en vía general (700 m hasta el punto medio) ni de 1.000 m en túnel. El que
  sale más largo se propone igual, con su `warning`: puede faltar un anclaje intermedio.
- En una estación los anclajes se encadenan a menos distancia que un solape y no se sabe emparejarlos: esos
  cantones se dan de alta a mano.

Con `anchorageCode` cuentan, en vez de esos, los perfiles cuyos códigos de anclaje lo contienen (`AnFW`, para
los tramos de feeder). No guarda nada: se revisan y se dan de alta. La longitud propuesta es la distancia
entre los dos kp, que el hilo real corrige.

## Parte diario (`daily_report`)

Lo que hizo un equipo en una fecha y un turno: quién trabajó y cuántas horas (una copia de la dotación del
equipo ese día, editable), con qué vehículos (otra copia, la de los vehículos del equipo), sus líneas de avance (actividad + elemento o cantón + cantidad) y sus líneas de
material. `DRAFT → SUBMITTED → APPROVED`; rechazar lo devuelve a `DRAFT` con su motivo.

Reglas:

- Un parte por equipo, fecha y turno (409 `RPT-001`). El equipo tiene que estar activo y trabajar en ese
  paquete.
- Nace con la dotación del equipo (jefe y linemen) a 8 horas cada uno. `PUT /people` sustituye la lista
  entera: se quita al ausente, se ajustan las horas y se añade un refuerzo de otro equipo de construcción
  **activo** (400 si no es de ninguno); quien ya estaba en el parte se queda aunque su equipo se dé de baja.
- Nace también con los vehículos del equipo (`daily_report_vehicle`: su id, su código y su nombre de ese día).
  `PUT /vehicles` sustituye la lista entera, que puede ir vacía: solo en borrador (409 `RPT-001`) y dentro del
  ámbito de quien escribe (403 `SCP-403`), como las personas. Cada vehículo nuevo tiene que ser uno **activo**
  de la flota (`fleet_vehicle`), sea o no del equipo: uno prestado también trabaja; uno que la flota no conoce
  o que está de baja es 400. El que ya estaba se queda como era.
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
  contra el proyecto del paquete (`EP-<id>`), con el código del parte como
  referencia externa y **la propia línea como clave de idempotencia**
  (`mto-production:material-usage:<id>`): repetirla, o pedirla dos veces a la vez, no saca el material dos
  veces. El proyecto se guarda en la línea en cuanto se encuentra, y **sin él no se pide la salida**: el
  cuerpo tiene que ser el mismo en cada reintento, y una salida sin proyecto repetida después con él sería otra
  petición con la misma clave (409 `IDEM-001` del almacén, con el material quizá ya fuera). `mto-stock` crea
  ese proyecto al recibir el paquete; mientras no lo tenga, la línea espera `PENDING`, con su motivo: seguro
  que no salió, y se puede quitar. El proyecto se busca una vez por pasada, no una por línea.
- **La salida dice de qué parte viene.** Además de la referencia externa (el código, como siempre), el cuerpo
  lleva `origin: {type: "PRODUCTION_REPORT", id, code}`, con el id y el código del parte: con el id, Almacén
  enlaza el movimiento a la ficha del parte (`/produccion/partes/{id}`). Va en toda salida, también la que se
  repite al sincronizar o en la vuelta de reintento. En `mto-stock` el origen es lo único del cuerpo que no
  cuenta en la huella de la clave de idempotencia: repetir con él una salida que quedó en duda antes de que
  este servicio lo mandara devuelve lo ya hecho (sin origen: lo anterior no se inventa), no un 409 `IDEM-001`.
  Un `mto-stock` anterior ignora la clave, pero se despliega antes. La clave, la referencia y las notas no
  cambian.
- **Una línea queda en duda antes de que su salida viaje.** Justo antes de pedirla, con su parte bloqueado,
  la línea se marca `FAILED` con su proyecto, y la respuesta del almacén sustituye la marca. Así una salida
  que pudo viajar nunca se queda sin su línea, pase lo que pase entre medias: el plazo, el parte devuelto a
  borrador, el proceso que muere. `FAILED` es solo eso, «pudo salir»: lo que seguro no viajó sigue o vuelve a
  `PENDING` (y se puede quitar): sin proyecto todavía, no empezada al cumplirse el plazo, o una petición que no
  salió de este servicio (`StockNotCalledException`: el circuito abierto que ni llamó, Keycloak que no dio el
  token, o sin conexión con `mto-stock`: rechazada, sin abrirse en su plazo, un host que no se resuelve). Un
  plazo de lectura, una conexión cortada a medias o un 5xx no lo aseguran: `FAILED`. Para el circuito `stock`
  todos son una caída, viajaran o no.
- **Dos conversaciones sobre la misma línea no se pisan.** El botón de sincronizar y la vuelta programada
  pueden pedir la misma línea a la vez (con la misma clave: el almacén la saca una vez). Cada marca sube la
  `version` de la línea, y lo que una conversación tenga que apuntar que no sea «salió» (un rechazo, «no
  viajó») solo se apunta si la línea sigue como la dejó su propia marca: si otra la marcó después, su salida
  puede estar en el aire, y la línea sigue en duda hasta que esa conteste.
- **Caso residual: un borrador del que sale material.** Si la salida se pidió y quedó sin respuesta (un plazo
  de lectura, la conexión cortada) y el supervisor rechaza el parte, la línea está en duda en un borrador. A
  `mto-stock` no se le puede preguntar por una salida, solo repetirla con su clave: la vuelta la repite, y si
  la primera no había llegado, es entonces cuando el material sale, con el parte en borrador. Es el precio de
  no dejar nunca una salida hecha sin su línea; la línea queda `SYNCED` y no se quita, y si el parte no se
  vuelve a enviar, el material se devuelve con un ajuste en Almacén. Lo que seguro no viajó (arriba) no entra
  aquí: sigue `PENDING` y la vuelta no lo pide en un borrador.
- **El almacén nunca falla el parte.** Las salidas se piden después de confirmar el envío, fuera de su
  transacción: si `mto-stock` no contesta la línea queda `FAILED`, y si dice que no, `REJECTED` con su código
  y su motivo. Al enviar, la pasada para en la primera línea que el almacén no contesta (las demás siguen
  `PENDING`), y toda ella tiene un plazo (`app.stock.sync.deadline`, 10 s, por debajo de los 15 s del
  gateway): cumplido, la línea que estaba en el aire queda `FAILED` (sin respuesta: su salida pudo llegar), las
  que no se llegaron a pedir siguen `PENDING` y la petición responde. El almacén se llama en otro hilo, y solo
  el de la petición escribe en la base. Con `app.stock.enabled=false` las líneas se quedan `PENDING`.
- **Lo que no salió se reintenta solo.** Cada 5 minutos (`app.stock.sync-retry.*`) una vuelta pide la salida
  de las líneas `FAILED` o `PENDING` de partes enviados o aprobados, con la clave de su línea y el mismo
  cuerpo: lo que el almacén ya hubiera hecho no se hace dos veces (mientras recuerde la clave, 30 días). Las
  `FAILED` (en duda) se confirman también en un parte devuelto a borrador: ya se pidieron, y sin eso nadie
  las liquidaría antes de que el almacén olvide su clave; las `PENDING` de un borrador no se piden. Para
  en la primera que el almacén no contesta y la vuelta siguiente empieza por la de después; deja en paz lo
  cambiado en el último minuto (un parte recién enviado tiene su propia pasada), y con varias réplicas corre
  en una sola (`SessionAdvisoryLock`, un cerrojo de aviso de sesión de PostgreSQL). Una `REJECTED` no se
  reintenta sola: el almacén dijo que no. A mano se reintenta con `sync`, dentro del ámbito de quien escribe.
- Lo que ya salió (`SYNCED`) no cambia ni se quita, tampoco en un parte devuelto a borrador: el material
  salió del almacén. Tampoco se quita la que se quedó sin respuesta (`FAILED`): su salida pudo llegar, y solo
  su clave lo confirma. Se quitan la que aún no se pidió y la que el almacén rechazó. Un borrador con una línea
  que no se puede quitar tampoco se borra (409 `RPT-001`). Al volver a enviarlo solo se piden las que faltan.

## Avance

No se guarda: se calcula (`ProgressQueryRepository`). Cuenta lo de partes **enviados y aprobados**, y lo puesto a
mano.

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

## El panel

`GET /progress/dashboard` dice cómo avanza la obra, un paquete o una vía en un periodo. No guarda nada: sale de las
líneas de avance, de sus partes y de los objetivos. Lo calcula `WorkProgress`, **la misma cuenta que el avance de
arriba**, así que el panel y el resumen no pueden decir dos cifras distintas.

- **El periodo.** Sin decirlo es la obra entera: del primer parte o el primer objetivo al último objetivo, o a hoy si
  ya pasó; diez años como mucho. El avance es el que había su último día, u hoy si acaba después (`asOf`). El total
  es siempre lo que hay que hacer hoy: no se guarda desde cuándo existe cada cosa.
- **Lo puesto a mano no dice cuándo se hizo**: cuenta desde el principio (la curva empieza donde está) y no es de
  ningún mes. Cada actividad dice cuánto es (`undated`).
- **Frente a lo previsto** (`gap`) solo se comparan las actividades con objetivo, lo real y lo previsto de las mismas.
- **El ritmo** (`WorkPace`) es lo ganado en los últimos 90 días, o desde el primer parte si hace menos, llevado a un
  mes; y a ese paso, cuándo acabaría. Es una regla de tres, no un programa: sin avance no hay fecha, y a más de
  veinte años tampoco.
- **La situación** de una actividad (`ActivitySituation`) es una de seis: `FINISHED` (todo hecho, no lo que redondea
  al 100 %), `AHEAD`, `ON_TRACK`, `BEHIND`, `NOT_DUE` (aún no toca y no se ha empezado) o `UNPLANNED` (sin objetivo).
- **Los partes y las horas** son los del periodo; las horas, de los enviados y aprobados. Un parte no es de una vía: de
  una son los que tienen alguna línea sobre ella, y de sus horas, la parte de sus líneas que es suya.
- **Los nombres** de paquetes y vías son los de `infrastructure_name`, que guardan sus eventos. Sin nombre, la
  respuesta lo dice con un nulo y quien la pinta usa el id.

El mismo panel sale en `.xlsx`, con gráficas de Excel sobre sus datos, y en PDF (`?format=`). Los ficheros van en
inglés, como los de `mto-maintenance`: una actividad se nombra por su código («Pole erection»), porque el catálogo está
en español.

## Avance puesto a mano (`progress_marking`)

Lo normal es que el avance entre por los partes. Lo que ya estaba hecho en una línea **antes de esta aplicación** se
pone a mano, sin inventar partes (falsearían el rendimiento y pedirían un equipo y unas horas que nadie sabe):
`POST /progress/markings`, con `production-supervise` **y** `production-write`, porque no hay un parte que alguien
apruebe después.

- **Es una línea de avance más** (`progress_entry`), que en vez de su parte lleva su marca: uno de los dos
  (`chk_progress_entry_origin`). Por eso el índice único de siempre impide contar dos veces lo mismo, venga de
  donde venga, y los metros de un cantón se suman todos juntos.
- **Vale para todas las actividades activas**, y solo donde aplican (la misma regla de siempre). Se marca todo lo
  que les falta en unas vías, o en el paquete entero sin ninguna; o solo sobre los elementos y los cantones que se
  digan. Un poste vale también para lo que cuelga de él: sus ménsulas y sus seccionadores. Con algo elegido, cada
  actividad necesita su selección (400 si no): una de tendido nunca marca la vía entera por descuido.
- **Marcar solo rellena lo que falta.** Lo que está en un parte, aunque sea un borrador, no se toca, y la
  respuesta dice cuánto es. Pedir lo mismo dos veces no marca nada la segunda ni deja una marca vacía.
- **Un cantón se marca entero o entre dos KP** (`WireRunFill`), con su fila bloqueada: se rellenan los huecos que
  dejan los tramos ya dichos, sin pasar de su longitud, y si con eso queda cubierto de punta a punta el último
  trozo se lleva lo que falte (la longitud del hilo no siempre es la distancia entre sus KP). Si algo de lo ya
  registrado no dice dónde, lo que falta tampoco lo dice.
- **Desmarcar** (`/clear`) quita de unos elementos o cantones lo puesto a mano, y solo eso: lo de un parte se
  cambia en su parte. Un cantón se desmarca entero. **Deshacer** (`/{id}/undo`) quita lo que quede de una marca y
  la deja en la lista, con quién la puso y quién la quitó; una segunda vez es 409 `PRG-001`.
- **Cuenta al momento** en el avance, el mapa y la tira (la celda es `DONE`, sin parte y con su `markingId`), y no
  en el rendimiento: no lo hizo ningún equipo de estos. No gasta material.
- **No publica hitos**: no es noticia. Llegar así al 100 % apunta el hito sin parte y sin publicarlo, para que el
  siguiente parte que toque esa actividad no lo cuente como nuevo; al quitar lo marcado se olvida, y el parte que
  lo complete después sí lo publica.
- Quien marca o desmarca en un paquete toma su turno (un bloqueo consultivo de transacción). Un parte no: con él
  decide el índice único, y los dos insertan en el mismo orden.

## Hitos

Una actividad que llega al 100 % en una vía o en un paquete es un hito. Se miran al enviar un parte, solo
para las actividades y las vías que toca. La fila de `progress_milestone` hace que el evento
`milestone.reached` se publique **una vez**; un hito alcanzado no se retira si después aparece más que
hacer.

## Equipos y ámbito

Los equipos son los de disciplina `CONSTRUCTION` de `mto-resources`; los de mantenimiento se ignoran. Un
equipo se compone de personas (su jefe, su supervisor, su jefe de supervisores y sus linemen, cada una con su
`userId` de Keycloak si lo tiene) y de vehículos (`vehicles [{id, code, main}]`, el principal marcado), todo
tal como lo cuenta su evento. La flota (`fleet_vehicle`, `GET /vehicles`) es la foto mínima de los vehículos
de `mto-resources`: de ella sale qué vehículo puede nombrar un parte.

Tener `production-write` no basta para escribir el parte de cualquier equipo (`ProductionScope`): quien
figura, por su nombre de usuario y sin distinguir mayúsculas, en algún equipo de construcción activo (como
jefe, supervisor, jefe de supervisores o lineman) solo escribe los partes de sus equipos; fuera es 403
`SCP-403`. Quien no figura en ninguno, quien lleva `production-supervise` y todo con
`app.scope.enabled=false` no tienen límite. Leer nunca se limita.

## Sistemas de tendido: flexible, tranviaria, rígida, feeder y retorno

La obra no es siempre catenaria flexible ferroviaria. El metro (la Linha Rubi de Metro do Porto) es en gran parte
**catenaria rígida** en túnel (barras de carril conductor con el hilo de contacto dentro, colgadas de soportes
de techo) y **catenaria tranviaria** en superficie (hilo de contacto sin sustentador ni péndolas), y sus feeders y
su cable de retorno van por tramos propios, que no coinciden con los cantones.

Por eso cada tramo de tendido (`wire_run`) dice su **sistema** (`system`, `V13`), y cada actividad de tendido, a
qué sistemas aplica (`wire_systems`, que como su `scope` no cambia nunca):

| Sistema | Qué es | Actividades que le aplican |
|---|---|---|
| `FLEXIBLE` | catenaria con sustentador, hilo de contacto y péndolas. Es el valor por defecto, y lo que eran todos los cantones | feeder y retorno, sustentador, hilo de contacto, pendolado, regulación, repaso |
| `TRAMWAY` | catenaria tranviaria: solo hilo de contacto | hilo de contacto, regulación, repaso |
| `RIGID` | catenaria rígida | montaje de barras de carril conductor, colocación del hilo en el carril, regulación, repaso |
| `FEEDER` | un tramo de cable de feeder que no sigue un cantón | tendido de cable de feeder |
| `RETURN` | un tramo de cable de retorno | tendido de cable de retorno |

El avance de una actividad de tendido se mide solo sobre los tramos de sus sistemas, y registrar una sobre un tramo
de otro sistema se rechaza (400). El sistema de un tramo se cambia mientras no tenga nada registrado (después,
409 `PRG-001`): lo registrado se midió con las actividades del suyo. En el mapa, solo la catenaria (`FLEXIBLE`,
`TRAMWAY`, `RIGID`) da estado a un vano, que dice de cuál es (`spans[].system`); un feeder o un retorno salen como
su banda, y no pintan el vano.

Las actividades son las básicas (del MQT de la Linha Rubi, tomo 11): no se siguen los cables menores, las
protecciones ni la obra civil. La propuesta de cantones vale también para una vía de metro (`WireRunPlanner.planTrack`, sacado del caderno de la
Linha Rubi):

- La vía se parte donde cambia el sistema: un perfil es de rígida si lo dice su tipo de soporte (`OCR…`); el que no
  dice ninguno (`work_element.support_type_code` nulo) es del sistema del anterior, y no parte un tramo.
- **Un cantón de rígida va de un solape al siguiente** (el seccionamiento `OVERLAP` del perfil), sin emparejar nada
  porque el carril conductor no se compensa; el primero y el último llegan a los extremos del tramo, que es donde
  está la transición. No tiene longitud máxima. Se propone con `system: RIGID`.
- **Un tramo con poste** sale de sus anclajes de sustentador e hilo de contacto, como siempre (`An1CW`, `An2CW`: los
  de una tranviaria también), y además llega hasta la rígida que tenga al lado: de la transición al primer solape y
  del último a la otra. Sin anclajes, uno de punta a punta. Si es flexible o tranviaria no lo dicen los perfiles
  (los tipos de soporte se mezclan en un mismo cantón): lo dice quien pide la propuesta, con `system` (`FLEXIBLE`
  por defecto, o `TRAMWAY`).
- Con `anchorageCode`, lo de antes, de punta a punta de la vía y del `system` que se pida (`FEEDER`, `RETURN`).
- Una vía sin ningún soporte de rígida se propone exactamente como antes.

Un cantón propuesto «ya existe» si hay uno con sus mismos kp **y su mismo sistema**.
