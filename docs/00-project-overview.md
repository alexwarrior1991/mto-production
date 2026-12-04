# Visión general

`mto-production` es el control de producción de la obra de catenaria del dominio MTO: **cómo va la obra**.
Los equipos de construcción registran cada día lo que han hecho (el parte diario) y el servicio da el
avance por actividad, por vía y por paquete de ejecución (EP), comparado con lo previsto.

## Qué controla

La secuencia habitual de montaje de una catenaria, como catálogo de actividades editable:

| # | Actividad | Se mide sobre | Unidad |
|---|---|---|---|
| 1 | Replanteo | perfil | ud |
| 2 | Excavación de cimentación | perfil con cimentación | ud |
| 3 | Hormigonado de macizo | perfil con cimentación | ud |
| 4 | Macizo de anclaje | perfil con anclaje | ud |
| 5 | Izado de poste | perfil | ud |
| 6 | Pórtico | perfil con pórtico | ud |
| 7 | Vestido de poste (herrajes, tirantes, compensación) | perfil | ud |
| 8 | Montaje de ménsulas | ménsula | ud |
| 9 | Tendido de feeder / retorno | cantón | m |
| 10 | Tendido de sustentador | cantón | m |
| 11 | Tendido de hilo de contacto | cantón | m |
| 12 | Pendolado | cantón | m |
| 13 | Regulación y atirantado | cantón | m |
| 14 | Seccionadores | seccionador | ud |
| 15 | Aisladores de sección y agujas | aislador | ud |
| 16 | Puesta a tierra y señalización | perfil | ud |
| 17 | Verificación final | cantón | m |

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
