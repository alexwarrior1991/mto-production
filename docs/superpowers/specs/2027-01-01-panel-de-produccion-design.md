# Panel de producción

**Para qué.** Ver de un vistazo cómo avanza la obra, sobre todo por EP: cuánto lleva, si va en plazo, a qué ritmo y
qué es lo que se retrasa. Parecido al panel de mantenimiento, y como él, en pantalla, en PDF y en Excel.

**Qué se hace** (Producción > «Panel», `produccion/panel`, en las dos aplicaciones). La pantalla «Avance», con sus
tablas, se queda como está.

- Se mira toda la obra, un paquete o una vía, en un periodo; por defecto, la obra entera.
- Seis cifras: avance, puntos frente a lo previsto, ritmo, fin previsto (y cuándo acabaría a este ritmo), partes por
  aprobar y horas trabajadas.
- La curva de lo real y lo previsto; el avance por fase y por paquete o por vía, con la marca de lo previsto; las
  actividades por situación y las más atrasadas; lo hecho cada mes de la actividad que se elija; los partes por
  estado, y las horas y los partes de cada equipo.
- Un paquete lleva a sus vías, una vía al mapa, los partes a su lista y un equipo a Rendimientos.

**Reglas**

- Las cifras son de `mto-production` (`GET /progress/dashboard`), y su avance de hoy es el mismo que el de
  `GET /progress`: una sola cuenta para los dos (`WorkProgress`).
- El avance es el que había el último día del periodo, o el de hoy si acaba después. El total es siempre lo que hay
  que hacer hoy: de lo que se añadió o se quitó no se guarda desde cuándo.
- Lo puesto a mano no dice cuándo se hizo: cuenta desde el principio, y no sale en lo hecho cada mes.
- Lo previsto sale de los objetivos (`activity_target`). Sin ninguno solo se enseña lo real.
- El ritmo es lo ganado en los últimos 90 días, o desde el primer parte si hace menos.
- Los nombres de paquetes y vías se guardan de sus eventos (`infrastructure_name`, `V18`), para el PDF y el Excel. La
  pantalla completa con Infraestructura los que falten.

**Fuera**: la dotación prevista, el coste y un programa con dependencias.

**Formas de hacerlo**

1. **Calcularlo al pedirlo**, de las líneas de avance y los objetivos (la elegida): nada que se pueda quedar viejo, y
   lo corregido en un parte se ve en la curva de entonces.
2. Guardar una foto del avance cada día: más barato de leer, pero lo de antes de la aplicación no tendría curva y
   corregir un parte viejo no la cambiaría.
3. Montarlo en cada aplicación con lo que ya da la API: la misma cuenta escrita dos veces, y sin PDF ni Excel.
