# Realm de Keycloak para `mto-production`

Estos ficheros son la definición de lo que `mto-production` necesita en el servidor de identidad. Se
versionan para que la configuración de Keycloak se revise como cualquier otro cambio y para que los
entornos no diverjan. El único secreto es el de desarrollo de su cuenta de servicio, en
`mto-production-dev.json`.

## El realm es compartido

Todos los servicios del dominio viven en el **mismo realm** (`mto`). El realm base lo crea y lo posee
`mto-platform`, y cada servicio aporta desde su repositorio lo suyo. Este trae dos ficheros:

| Fichero | Qué aporta |
|---|---|
| `mto-production-partial-import.json` | El cliente `mto-production-api`, sus permisos, los perfiles funcionales `mto-production-*` y la cuenta de servicio `mto-production-svc` (registra en `mto-stock` la salida del material gastado en un parte). Vale para cualquier entorno. |
| `mto-production-dev.json` | El secreto de desarrollo de la cuenta de servicio (`mto-production-svc-secret`) y los usuarios de desarrollo, contraseña `local`: `produccion.lector`, `produccion.encargado` y `produccion.responsable`. Aparte a propósito, para aplicar lo anterior en un entorno desplegado sin arrastrarlos. |

Los aplica `mto-platform/keycloak/apply-partials.sh`, que fija el orden. Esta parcial va **detrás** de las
de `mto-notification`, `mto-configuration`, `mto-stock` y `mto-resources`: sus perfiles nombran roles de
esos cuatro clientes, y un perfil que nombra un rol que todavía no existe falla al importarse. El mismo
script concede a `mto-production-svc` sus roles `stock-read` y `stock-write` de `mto-stock-api`.

`mto-production` no declara ningún cliente de navegador: los de login (`mto-frontend` del realm base y
`mto-backoffice`) llevan un *audience mapper* hacia `mto-production-api`.

## Permisos y perfiles

Los **permisos** son roles de cliente de `mto-production-api` y son lo que comprueba el código
(`SecurityRoles`). Ninguno implica a otro (`ApiAuthorizationRulesTest`).

| Permiso | Concede |
|---|---|
| `production-read` | Todo `GET`/`HEAD` bajo `/api/v1/production` |
| `production-write` | Los partes diarios y sus líneas (avance, personas, material), y enviarlos |
| `production-supervise` | Aprobar y rechazar partes, y mantener cantones, actividades y objetivos. **Siempre junto con `production-write`**: la cadena pide los dos |
| `production-delete` | `DELETE`: un parte en borrador, una línea, un cantón |
| `ops-metrics` | Lectura de los endpoints de Actuator |
| `ops-write` | Operaciones de Actuator que modifican estado (`outbox`) |

Los **perfiles funcionales** son roles de realm compuestos y son lo que se asigna a las personas:

| Perfil | Agrupa |
|---|---|
| `mto-production-viewer` | `production-read`, `config-read` y `notification-inbox` |
| `mto-production-foreman` | `production-read`, `production-write`, `config-read`, `resources-read`, `stock-read` y `notification-inbox` |
| `mto-production-manager` | lo del encargado + `production-supervise`, `production-delete` y `notification-activity-read` |

`config-read`, `resources-read` y `stock-read` van en los perfiles porque el servicio solo guarda ids de
vías, EP, equipos y materiales, y las dos aplicaciones web los nombran pidiéndoselos a su servicio con el
token de la persona.

## Permiso no es ámbito

Tener `production-write` no basta para escribir cualquier parte: quien figura (por su nombre de usuario)
en algún equipo de construcción de `mto-resources` solo escribe los partes de sus equipos (403 `SCP-403`
fuera). Quien no figura en ninguno, o lleva `production-supervise`, no tiene límite. Los perfiles de puesto
(`mto-position-*`) viven en `mto-platform/keycloak/mto-positions-cross-service.json`: todos leen el avance, el
jefe de equipo escribe partes, el supervisor y el jefe de supervisores además supervisan, y el jefe de
construcción (`mto-position-chief-construction`, usuario de desarrollo `construccion.jefe`) lleva los cuatro
permisos de producción.
