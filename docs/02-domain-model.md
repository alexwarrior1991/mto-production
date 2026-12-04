# Modelo de dominio

> Estado: diseño aprobado. Las entidades llegan con las fases 1 y 2 (`05-development-roadmap.md`); este
> documento se completa con cada una.

## Elemento (`work_element`)

Lo que hay que construir, tal como lo dice `mto-configuration`: un `PROFILE` (un poste en una vía), una
`CANTILEVER` (una ménsula de un perfil), un `DISCONNECTOR` o un `SECTION_INSULATOR`. Es una foto: solo la
escriben los manejadores de datos maestros, con SQL nativo y la marca de secuencia dentro de la sentencia.
De un perfil se guarda lo que decide qué actividades le aplican: si tiene cimentación, anclaje y pórtico.

Un elemento borrado en el origen se desactiva y deja de contar en el total; lo ya registrado sobre él no
se borra.

## Actividad (`work_activity`)

El catálogo de `00-project-overview.md`. Cada una dice sobre qué se mide (`scope`), a qué elementos aplica
(`applicability`), su orden y su peso en el avance total. Su `code` no cambia nunca.

## Cantón (`wire_run`)

El tramo de hilo entre dos anclajes de una vía: `code`, vía, kp inicial y final y longitud. Sobre él se
miden en metros el tendido, el pendolado, la regulación y la verificación, con parciales.

## Parte diario (`daily_report`)

Lo que hizo un equipo en una fecha y un turno: quién trabajó y cuántas horas (una copia de la dotación del
equipo ese día, editable), sus líneas de avance (actividad + elemento o cantón + cantidad) y sus líneas de
material. `DRAFT → SUBMITTED → APPROVED`; rechazar lo devuelve a `DRAFT` con su motivo.

Reglas:

- Un parte por equipo, fecha y turno.
- Un elemento se hace una vez por actividad; los metros de un cantón no pasan de su longitud.
- Solo se registra lo que aplica y dentro del EP del parte.
- El avance cuenta lo de partes enviados y aprobados; un parte aprobado ya no cambia.

## Avance

No se guarda: se calcula (hecho / aplicable) por actividad, vía y EP, ponderado por el peso de cada
actividad para el total. Lo previsto es lineal entre el inicio y el fin de `activity_target`.

## Equipos y ámbito

Los equipos son los de disciplina `CONSTRUCTION` de `mto-resources`; los de mantenimiento se ignoran. Quien
escribe y figura en algún equipo de construcción solo escribe los partes de sus equipos (403 `SCP-403`);
quien no figura en ninguno, o supervisa, no tiene límite. Leer nunca se limita.
