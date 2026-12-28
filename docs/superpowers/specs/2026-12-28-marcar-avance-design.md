# Marcar avance a mano, sin parte diario

**Para qué.** Hay líneas que ya estaban avanzadas antes de la aplicación. Su avance hay que ponerlo rápido y
desde la web, sin inventar partes diarios (falsearían Rendimientos y pedirían equipo y horas). Lo nuevo sigue
entrando por los partes, que es lo normal.

**Qué se hace** (Producción > «Marcar avance», en las dos aplicaciones)

- Se elige el paquete y una, varias o todas sus vías.
- **Por actividad**: cada actividad con lo hecho de lo que hay que hacer, «Al 100 %» y «Elegir…»; por fase,
  «Toda la fase al 100 %».
- **Uno a uno**: los postes, las ménsulas, los seccionadores, los aisladores o los cantones de una vía en una
  tabla, una columna por actividad. Tocar una celda marca o desmarca esa actividad en ese elemento; con varias
  filas elegidas (a mano o «del poste X al poste Y») se marca o se desmarca de una vez. Un cantón, entero o entre
  dos KP.
- **Lo marcado**: qué se marcó, quién, cuándo y con qué nota, con «Deshacer».
- Una vía sin cantones los crea ahí mismo desde la propuesta que ya existe.

**Reglas**

- Vale para todas las actividades activas, y solo donde aplican.
- Marcar solo rellena lo que falta. Lo que está en un parte, aunque sea un borrador, no se toca, y la respuesta
  dice cuánto es. Desmarcar solo quita lo marcado a mano.
- Cuenta al momento en el panel, el mapa y la tira. No cuenta en Rendimientos ni gasta material.
- No publica `milestone.reached`.
- Es de quien aprueba partes: `production-supervise` **y** `production-write`.

**Fuera**: un porcentaje suelto sin decir sobre qué; marcar un trozo de un cantón y desmarcar solo una parte de él.

**Formas de hacerlo**

1. **Una línea de avance sin parte** (la elegida): `progress_entry` lleva su parte o su marca
   (`progress_marking`), uno de los dos. El índice único de siempre impide contar dos veces lo mismo, y el mapa y
   la tira saben qué postes pintar.
2. Partes inventados: valdrían todas las pantallas sin tocar nada, pero falsean Rendimientos y piden equipo, turno
   y horas que nadie sabe.
3. Guardar un porcentaje por actividad y vía: lo más corto, pero el mapa no sabría qué postes pintar y los partes
   contarían otra vez lo mismo.
