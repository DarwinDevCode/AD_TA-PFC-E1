# Acuerdo técnico de TA-PFC-E2

| Campo | Valor |
| --- | --- |
| Responsable | SANCHEZ VERA DARWIN JOEL (Arquitecto) |
| Fecha de cierre | 2026-12-04 |
| Base | Anexo A de la distribución de E2 y diseño del SGAC en FORM-TL-02 (C4 de nivel 3 y ADR del taller) |
| Alcance | Interfaces que comparten el gateway, Keycloak, Postulaciones, Notificaciones, el contrato y Compose |
| Cambios | Después de este acuerdo, un cambio se pide con un issue asignado a los afectados y no se aplica hasta que lo aprueben |

Los valores del Anexo A que no aparecen modificados aquí quedan confirmados tal como están. Las ramas `build/E2-60-infraestructura`, `feat/E2-61-openapi-poc`, `feat/E2-58-esquema-evento` y `feat/E2-63-postulaciones` ya trabajan con ellos; este acuerdo cierra lo que esas ramas dejaron pendiente.

## 1. Repositorio y flujo de trabajo

| Punto | Acuerdo |
| --- | --- |
| Repositorio | `https://github.com/DarwinDevCode/AD_TA-PFC-E1` |
| Ramas | Una por issue: `tipo/E2-NN-descripcion` (`CONTRIBUTING.md`) |
| Integración | Pull request con `Closes #NN` y **Create a merge commit**; nunca *Squash* |
| Revisión | Luis revisa los PR de Darwin, Darwin los de Melanie y Melanie los de Luis, en un máximo de 3 horas dentro de la jornada |
| Propiedad | Cada archivo tiene un dueño (Anexo B). Para cambiar un archivo ajeno se abre un issue a su dueño |

## 2. Versiones

| Componente | Versión fijada | Motivo |
| --- | --- | --- |
| Java | 21 (LTS) | Igual que el antecedente y que Postulaciones |
| Spring Boot | 3.5.9 | Ya la usa `src/postulaciones/`; los tres proyectos usan la misma |
| Spring Cloud | 2025.0.3 | El tren 2025.0.x es el compatible con Spring Boot 3.5.x según la tabla oficial de Spring Cloud. Aporta Spring Cloud Gateway 4.3.5 y Spring Cloud CircuitBreaker 3.3.3 |
| Maven | 3.9.11 mediante Maven Wrapper 3.3.4 | El mismo `maven-wrapper.properties` en los tres proyectos |
| Imágenes de compilación y ejecución | `eclipse-temurin:21-jdk` y `eclipse-temurin:21-jre` | Dockerfile multietapa de ADR-005 |
| PostgreSQL | `postgres:17.7` | Probada por Melanie en la infraestructura de Compose (PR #64) |
| RabbitMQ | `rabbitmq:4.2.2-management` | Probada por Melanie en la infraestructura de Compose (PR #64) |
| Keycloak | `quay.io/keycloak/keycloak:26.8.2` | Última versión estable publicada al cerrar el acuerdo; admite la sustitución de variables al importar el realm |

No se usa la etiqueta `latest` en ninguna imagen.

## 3. Contenedores de la PoC

| Contenedor | Dueño | Puerto interno | Publicado al host | Base de datos | Salud |
| --- | --- | --- | --- | --- | --- |
| `gateway` | Darwin | 8080 | Sí, `${GATEWAY_PUERTO_HOST}:8080` | Ninguna | `GET /actuator/health` |
| `keycloak` | Darwin | 8080 (HTTP) y 9000 (gestión) | No; se entra por `/auth/**` | `bd-identidad` | `GET /auth/health/ready` en el puerto 9000 |
| `postulaciones` | Melanie | 8081 | No | `bd-postulaciones` | `GET /actuator/health` |
| `notificaciones` | Luis | 8085 | No | `bd-notificaciones` | `GET /actuator/health` |
| `rabbitmq` | Melanie | 5672 | No | Volumen propio | `rabbitmq-diagnostics` |
| `bd-identidad`, `bd-postulaciones`, `bd-notificaciones` | Melanie | 5432 | No | Un PostgreSQL y un volumen por servicio | `pg_isready` |

Puertos reservados para la Semana 7: Elegibilidad 8082, Evaluación 8083 y Seguimiento 8084. Las fichas completas del gateway y de Keycloak están en `gateway/README.md` e `infra/keycloak/README.md`.

## 4. Rutas del API Gateway

| Ruta externa | Destino | Métodos | Estado en la PoC |
| --- | --- | --- | --- |
| `/auth/**` | `keycloak:8080` | GET, POST | Activa |
| `/api/v1/convocatorias/**` | `postulaciones:8081` | GET, POST | Activa |
| `/api/v1/postulaciones/**` | `postulaciones:8081` | GET, POST, PUT | Activa |
| `/api/v1/notificaciones/**` | `notificaciones:8085` | GET | Activa |
| `/api/v1/evaluaciones/**` | `evaluacion:8083` | GET, POST, PUT | Diseñada (Semana 7) |
| `/api/v1/ayudantias/**` | `seguimiento:8084` | GET, POST, PUT | Diseñada (Semana 7) |
| Elegibilidad | — | — | No se expone; solo la llama Postulaciones (I-05) |

| Comportamiento | Valor acordado |
| --- | --- |
| Orden de los filtros | ① validación del JWT → ② cuota de solicitudes → ③ enrutamiento |
| Acceso libre | `/auth/**` y `/actuator/health`; todo `/api/**` exige JWT; cualquier otra ruta, 403 |
| Tiempo de espera por ruta | 3 s, con un disyuntor por servicio |
| Servicio caído o lento | 503 en `application/problem+json` con un mensaje para el usuario |
| Reintentos | Solo en GET: 2 reintentos ante error de conexión, 502, 503 o 504, dentro de los 3 s |
| Cuota por usuario (`sub`) en `/api/**` | 60 solicitudes por minuto, ráfaga de 20 |
| Cuota por IP en `/auth/**` | 120 solicitudes por minuto, ráfaga de 30 |
| Cuota agotada | 429 en `application/problem+json` con la cabecera `Retry-After` |
| Instancias | Una sola instancia del gateway en E2 a E4 (ADR-006) |
| Cabecera `Authorization` | Se reenvía sin cambios al servicio de destino |

## 5. Identidad y JWT

| Punto | Acuerdo |
| --- | --- |
| Realm | `sgac` |
| Roles de realm | `estudiante`, `docente`, `coordinador`, `comision`, `decano`, `administrador`. «Ayudante» no es un rol: es un estudiante con una ayudantía |
| Claims usados | Roles en `realm_access.roles`; identidad del usuario en `sub`. Cada servicio convierte los roles en `ROLE_<rol>` |
| Clientes | `sgac-web`: público, flujo de código con PKCE S256, para el cliente Angular (diseño). `sgac-pruebas`: público con concesión directa, solo para la PoC local |
| Usuarios de prueba | `estudiante.prueba` (rol `estudiante`) y `coordinador.prueba` (rol `coordinador`), con datos ficticios. Su contraseña sale de `PRUEBAS_CLAVE_USUARIOS` |
| Mapeo de `/auth/**` | Keycloak sirve todo bajo `/auth` (`KC_HTTP_RELATIVE_PATH=/auth`). El gateway enruta `/auth/**` sin quitar el prefijo |
| Emisor externo (`iss`) | `http://localhost:8080/auth/realms/sgac` en `SGAC_ISSUER_EXTERNO`. Keycloak lo fija con `KC_HOSTNAME=http://localhost:${GATEWAY_PUERTO_HOST}/auth`; si cambia el puerto, cambian los dos |
| JWKS interno | `http://keycloak:8080/auth/realms/sgac/protocol/openid-connect/certs` en `SGAC_JWKS_INTERNO` |
| Validación | El gateway y cada servicio validan firma (JWKS en caché), expiración y emisor. No consultan el *discovery* de Keycloak |
| Obtención del token | `POST http://localhost:8080/auth/realms/sgac/protocol/openid-connect/token` con `grant_type=password`, `client_id=sgac-pruebas`, `username` y `password` |
| Vida de los tokens | Acceso: 5 min. Renovación: el *refresh token* vale mientras la sesión no pase 30 min sin uso, con un máximo de 10 h |
| Errores | Token ausente o inválido: 401. Rol no permitido: 403. Ambos en `application/problem+json` |
| Llamadas entre servicios (I-05, I-07) | Diseño para la Semana 7: credenciales de cliente de Keycloak (ADR-006). En la PoC no hay llamadas entre servicios |

## 6. Endpoints de la PoC

Se confirman sin cambios las operaciones de la Tabla 7 del Anexo A: `GET` y `POST /api/v1/convocatorias`, `POST /api/v1/postulaciones`, `GET /api/v1/postulaciones/{postulacionId}` y `GET /api/v1/notificaciones`. La postulación queda en `ENVIADA` con la validación en `PENDIENTE`, porque Elegibilidad se implementa en la Semana 7.

## 7. Evento `postulacion.estado-cambiado` (versión 1)

Se confirma el apartado A.7 del Anexo A sin cambios: exchange `sgac.eventos` (*topic*, durable), cola `notificaciones.avisos`, DLX `sgac.eventos.dlx` con cola `notificaciones.avisos.dlq`, entrega «al menos una vez» con outbox y consumidor idempotente por `idEvento`. El esquema formal es `api/eventos/postulacion-estado-cambiado-v1.schema.json` (Luis).

## 8. Convenciones del API

Se confirma el apartado A.8: versión en la ruta (`/api/v1`), recursos en plural, JSON en *camelCase*, fechas ISO 8601 en UTC, 201 con `Location`, paginación con `page` y `size` (20 por defecto, 100 como máximo) y errores RFC 9457 con `errores[]` en las validaciones. El contrato usa OpenAPI 3.0.3.

## 9. Variables de entorno

| Ámbito | Variables | Quién las lee |
| --- | --- | --- |
| Imágenes | `POSTGRES_TAG=17.7`, `RABBITMQ_TAG=4.2.2-management` | Compose |
| Gateway y emisor | `GATEWAY_PUERTO_HOST`, `SGAC_ISSUER_EXTERNO`, `SGAC_JWKS_INTERNO` | Gateway, Postulaciones, Notificaciones |
| Keycloak | `KC_ADMIN_USUARIO`, `KC_ADMIN_CLAVE`, `BD_IDENTIDAD_USUARIO`, `BD_IDENTIDAD_CLAVE`, `PRUEBAS_CLAVE_USUARIOS` | Keycloak y `bd-identidad` |
| Postulaciones | `BD_POSTULACIONES_USUARIO`, `BD_POSTULACIONES_CLAVE` | Postulaciones y `bd-postulaciones` |
| Notificaciones | `BD_NOTIFICACIONES_USUARIO`, `BD_NOTIFICACIONES_CLAVE` | Notificaciones y `bd-notificaciones` |
| Mensajería | `RABBITMQ_USUARIO`, `RABBITMQ_CLAVE` | RabbitMQ, Postulaciones y Notificaciones |

`SGAC_JWKS_INTERNO` se añade al Anexo A porque Postulaciones ya la usa y el gateway la necesita. Las URI de destino del gateway tienen como valor por defecto el nombre del contenedor y no necesitan variables en Compose. Ningún servicio recibe la clave de la base de otro.

## 10. Decisiones pendientes del Anexo A (A.11)

| N.º | Decisión | Resultado | Responsable |
| --- | --- | --- | --- |
| 1 | Versiones exactas | Tabla del apartado 2 | Darwin |
| 2 | Operaciones internas I-05 e I-07 en el contrato | Se incluyen en `api/openapi.yaml` con la etiqueta «interno, no expuesto por el gateway», para que la matriz cite un solo contrato. I-05 debe coincidir con `src/contrato/elegibilidad-v1.yaml` (1.0.0), que se conserva como referencia de E1 | Darwin y Luis |
| 3 | Mapeo de `/auth/**` y emisor | Keycloak bajo `/auth`, sin reescritura en el gateway; emisor del apartado 5 | Darwin |
| 4 | Observaciones de Angello | Apartado 11 | Darwin |
| 5 | Retiro de `src/servicio-b-postulaciones/` | Lo decide Melanie. A la fecha del acuerdo no se ha retirado (PR #64). Elegibilidad en Python se conserva hasta la Semana 7 | Melanie |

## 11. Respuesta a la revisión de Angello (FORM-TL-02, 29-11-2026)

| Observación | Decisión | Dónde queda |
| --- | --- | --- |
| La cuota del gateway en memoria se duplica si hay dos instancias | Se aplica: el gateway funciona con una sola instancia, reinicio automático y comprobación de salud. Si se necesita escalarlo, la cuota pasa a Redis con el `RequestRateLimiter` estándar mediante un ADR nuevo | ADR-006 |
| RF-05 tiene dos servicios dueños | Se aplica: se conserva el número RF-05 para no renumerar los 12 RF de E1 y se divide en RF-05a (consultar el estado, Postulaciones) y RF-05b (recibir avisos de cambios de estado, Notificaciones) | ADR-003 |
| El descarte de Kafka no tiene ADR | Se aplica de otra forma: el descarte, con sus tres razones, se registra en ADR-004 (comunicación), porque la numeración del enunciado reserva ADR-006 para el gateway | ADR-004 (Luis) |
| La cuota no tiene una cifra de partida | Se aplica: 60 solicitudes por minuto por usuario y 120 por IP en `/auth/**`; el cálculo está en ADR-006. La medición fina queda para la PE-U2 | ADR-006 |

## 12. Servicio dueño de cada RF (para la matriz)

| RF | Servicio dueño | RF | Servicio dueño |
| --- | --- | --- | --- |
| RF-01 | Postulaciones | RF-07 | Evaluación |
| RF-02 | Postulaciones | RF-08 | Evaluación |
| RF-03 | Elegibilidad | RF-09 | Seguimiento |
| RF-04 | Postulaciones | RF-10 | Seguimiento |
| RF-05a | Postulaciones | RF-11 | Seguimiento |
| RF-05b | Notificaciones | RF-12 | Seguimiento |
| RF-06 | Evaluación | | |

Notificaciones también entrega los avisos que generan RF-08 y RF-11, pero el dueño de esos requisitos es el servicio que registra el cambio. El gateway y Keycloak no tienen RF: se justifican con RNF-02, RNF-03, RNF-06, RNF-08 y RNF-11.

## 13. Confirmación

| Integrante | Rol | Confirmación |
| --- | --- | --- |
| SANCHEZ VERA DARWIN JOEL | Arquitecto | Autor del acuerdo |
| MUÑOZ VERA MELANIE MICHELLE | Líder de Desarrollo y Responsable de Calidad | Pendiente (comentario en su issue) |
| QUINTERO RICO LUIS DAVID | Responsable de Documentación | Pendiente (comentario en su issue) |
