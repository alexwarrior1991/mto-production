# mto-production

Control de producción de la obra de catenaria del dominio MTO: **cómo va la obra**. Los equipos de
construcción registran cada día lo que han hecho (cimentaciones, postes, vestido, ménsulas, tendido,
pendolado, regulación...) y el servicio da el avance por actividad, vía y paquete de ejecución, comparado
con lo previsto.

API **Spring Boot 4.2 / Java 25**. La documentación va numerada en [`docs/`](docs/README.md);
[`keycloak/README.md`](keycloak/README.md) explica el lado del realm.

## Cómo encaja

| Qué | De quién | Cómo llega |
|---|---|---|
| Qué hay que construir (perfiles, ménsulas, seccionadores, aisladores) | `mto-configuration` | Eventos de datos maestros, a una foto propia |
| Quién construye y con qué (equipos de construcción, con sus personas y sus vehículos, y la flota) | `mto-resources` | Eventos de equipo y de vehículo, a una foto propia |
| El material que se gasta | `mto-stock` | Salida idempotente por su API, al enviar el parte, con la cuenta de servicio `mto-production-svc` y con su origen (`PRODUCTION_REPORT`, el id y el código del parte) |
| Los avisos | `mto-notification` | Lee los eventos que este servicio publica (fase 5) |
| Las pantallas | `mto-frontend` y `mto-backoffice` | Por `mto-gateway`, prefijo `/api/production` (fase 3) |

El estado de cada fase está en [`docs/05-development-roadmap.md`](docs/05-development-roadmap.md).

## Comandos

```bash
./mvnw compile
./mvnw test                                   # Docker para Testcontainers, o TEST_DATABASE_* hacia un PostgreSQL
./mvnw test -Dtest=MessagingLayerTest         # una clase
./mvnw spring-boot:run                        # perfil dev: puerto 8091, Swagger abierto
```

Sin Docker, los tests con base de datos usan un PostgreSQL a mano:

```bash
TEST_DATABASE_URL=jdbc:postgresql://localhost:5432/mto_production_test \
TEST_DATABASE_USERNAME=... TEST_DATABASE_PASSWORD=... ./mvnw test
```

## Entorno local

La infraestructura (PostgreSQL, RabbitMQ, Keycloak, el colector de trazas) la levanta `mto-platform`:

```bash
cd ../mto-platform && docker compose --profile all up -d && ./keycloak/apply-partials.sh
```

`compose.yaml` aquí trae **solo la aplicación**, para correr una imagen construida en local contra esa
infraestructura (`cp .env.example .env`, y `docker compose up -d --build`).

- Puerto **8091** en `dev`; el contenedor escucha en 8080.
- Swagger UI: `http://localhost:8091/swagger-ui.html` (`dev`); OpenAPI: `/v3/api-docs`.
- Perfiles `dev` (por defecto), `test`, `prod`.
- Usuarios de desarrollo (contraseña `local`): `produccion.lector`, `produccion.encargado`,
  `produccion.responsable`.

Nada espera a Keycloak ni a una conexión de la base más que los 15 s del gateway
(`docs/01-architecture.md`, *Las llamadas a Keycloak y sus plazos*): el token de la cuenta de servicio
(`KEYCLOAK_TOKEN_CONNECT_TIMEOUT`/`KEYCLOAK_TOKEN_READ_TIMEOUT`, 2 s / 5 s), el JWK Set
(`KEYCLOAK_JWK_SET_CONNECT_TIMEOUT`/`KEYCLOAK_JWK_SET_READ_TIMEOUT`, 2 s / 3 s) y el pool
(`DATABASE_POOL_CONNECTION_TIMEOUT`, 10000 ms, y después 503 `APP-503`). La conexión con el broker se abre con
`SPRING_RABBITMQ_CONNECTION_TIMEOUT` (5 s, en vez de los 60 s del cliente de RabbitMQ). Tampoco a `mto-stock`: cada llamada
tiene un plazo total (`APP_STOCK_READ_TIMEOUT`, 8 s) y pasa por el circuito `stock` (`APP_STOCK_CB_*`), enviar un
parte espera a sus salidas como mucho `APP_STOCK_SYNC_DEADLINE` (10 s), y lo que no salió se reintenta solo cada
`APP_STOCK_SYNC_RETRY_INTERVAL` (5 min; `APP_STOCK_SYNC_RETRY_ENABLED=false` lo apaga).

**El panel** (`GET /progress/dashboard`) sale también en `.xlsx` y en PDF, en inglés; la zona en la que dicen cuándo se
generaron es `APP_REPORT_TIME_ZONE` (`Asia/Jerusalem`, como en `mto-maintenance`). Los nombres de los paquetes y las
vías llegan por evento (`V18`): en una instalación que ya tenía datos, **republica «Todo» una vez** desde Trabajos para
que los ficheros los lleven.

## Carga inicial

Tras desplegarlo por primera vez, lo que ya existía en los productores se trae republicándolo allí: los
perfiles, seccionadores y aisladores en `mto-configuration` (Trabajos > Republicar) y los equipos y los vehículos en
`mto-resources` (`POST /actuator/republish`).
