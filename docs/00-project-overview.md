# Visión general

`mto-production` es el control de producción de la obra de catenaria del dominio MTO: **cómo va la obra**.
Los equipos de construcción registran cada día lo que han hecho (el parte diario) y el servicio da el
avance por actividad, por vía y por paquete de ejecución (EP), comparado con lo previsto.

## Qué controla

La secuencia habitual de montaje de una catenaria, como catálogo de actividades editable:

| # | Actividad | Se mide sobre | Unidad | Instrucción |
|---|---|---|---|---|
| 1 | Replanteo | perfil | ud | PAC/IE/001 |
| 2 | Excavación de cimentación | perfil con cimentación | ud | 002 |
| 3 | Hormigonado de macizo | perfil con cimentación | ud | 003 |
| 4 | Macizo de anclaje | perfil con macizo de anclaje | ud | 003 |
| 5 | Izado de poste | perfil | ud | 004 |
| 6 | Pórtico | perfil con pórtico | ud | 004 |
| 7 | Vestido de poste (herrajes, tirantes) | perfil | ud | |
| 8 | Construcción de ménsulas en taller | ménsula | ud | 007, 008 |
| 9 | Montaje de ménsulas en el poste | ménsula | ud | 009 |
| 10 | Equipos de compensación | perfil donde se ancla la catenaria | ud | 006 |
| 11 | Tendido de feeder / retorno | cantón | m | 005 |
| 12 | Tendido de sustentador | cantón | m | 010 |
| 13 | Tendido de hilo de contacto | cantón | m | 010 |
| 14 | Pendolado | cantón | m | 011 |
| 15 | Repaso y puesta a punto de ménsulas | ménsula | ud | 036 |
| 16 | Regulación y atirantado | cantón | m | 006, 014 |
| 17 | Seccionadores | seccionador | ud | |
| 18 | Aisladores de sección y agujas | aislador | ud | 016 |
| 19 | Puesta a tierra y señalización | perfil | ud | 017 |
| 20 | Repaso y puesta a punto de la catenaria | cantón | m | 037 |

El orden es orientativo: registrar una actividad sin su anterior avisa, no bloquea.

## De dónde sale cada cosa

- **Qué hay que construir** es de `mto-configuration`: perfiles (un poste en una vía), ménsulas,
  seccionadores y aisladores llegan por sus eventos de datos maestros y se guardan como una foto
  (`work_element`). Este servicio nunca escribe allí.
- **Quién construye** es de `mto-resources`: sus equipos de disciplina `CONSTRUCTION`, con su jefe y sus
  linemen, llegan por evento (`production_team`).
- **El cantón** (el tramo de hilo entre dos anclajes, sobre el que se miden tendido, pendolado y
  regulación) no existe en ningún otro servicio: es de este (`wire_run`).
- **El material** que gasta un parte sale de `mto-stock` como una salida idempotente contra el proyecto
  del EP.
- **Los avisos** (un parte enviado o rechazado, un hito alcanzado) los da `mto-notification` a partir de
  los eventos que este servicio publica.

## Qué no hace

Certificaciones económicas y partidas con precio, programa de obra con dependencias (Gantt), exportación
a Excel o PDF y fotos del parte quedan fuera a propósito.

## Hermanos

`mto-configuration`, `mto-resources`, `mto-stock`, `mto-notification`, `mto-gateway`, `mto-frontend` y
`mto-backoffice` son repositorios independientes. La infraestructura local (PostgreSQL, RabbitMQ,
Keycloak, el colector de trazas) la levanta `mto-platform`.
