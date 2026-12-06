# API Gateway · PoC E2

Entrada única del SGAC (ADR-006). Proyecto Spring Cloud Gateway (WebFlux) con Spring Boot 3.5.9 y Spring Cloud 2025.0.3, según el acuerdo técnico (`docs/acuerdos/acuerdo-tecnico-e2.md`).

Cada solicitud pasa por tres pasos:

1. **Validación del JWT** (`SeguridadGateway`): `/auth/**` y `/actuator/health` son libres; `/api/**` exige un JWT con firma válida (JWKS interno de Keycloak, en caché), sin expirar y con el emisor externo acordado. Cualquier otra ruta responde 403. La cabecera `Authorization` llega sin cambios al servicio.
2. **Cuota de solicitudes** (`LimiteSolicitudes`): Bucket4j en memoria, por usuario (`sub`) en `/api/**` y por IP en `/auth/**`. Al agotarse responde 429 con `Retry-After`.
3. **Enrutamiento** (`application.yml`): un disyuntor por servicio con 3 s de espera y respaldo 503. Los GET se reintentan dos veces.

Todos los errores propios del gateway (401, 403, 429 y 503) se devuelven en `application/problem+json`.

## Rutas

| Ruta externa | Destino (valor por defecto) | Métodos | Disyuntor |
| --- | --- | --- | --- |
| `/auth/**` | `SGAC_URI_KEYCLOAK` (`http://keycloak:8080`) | GET, POST | `keycloak` |
| `/api/v1/convocatorias/**` | `SGAC_URI_POSTULACIONES` (`http://postulaciones:8081`) | GET, POST | `postulaciones` |
| `/api/v1/postulaciones/**` | `SGAC_URI_POSTULACIONES` (`http://postulaciones:8081`) | GET, POST, PUT | `postulaciones` |
| `/api/v1/notificaciones/**` | `SGAC_URI_NOTIFICACIONES` (`http://notificaciones:8085`) | GET | `notificaciones` |

`/api/v1/evaluaciones/**` y `/api/v1/ayudantias/**` están diseñadas para la Semana 7 y todavía no se configuran.

## Ficha del contenedor `gateway`

| Campo | Valor |
| --- | --- |
| Construcción | `build: ./gateway` (Dockerfile multietapa, usuario 10001) |
| Puerto | 8080 interno, publicado como `${GATEWAY_PUERTO_HOST}:8080`. Es el único puerto publicado de la PoC |
| Red | `servicios` |
| Variables obligatorias | `SGAC_ISSUER_EXTERNO`, `SGAC_JWKS_INTERNO` |
| Variables opcionales | `SGAC_URI_KEYCLOAK`, `SGAC_URI_POSTULACIONES`, `SGAC_URI_NOTIFICACIONES`, `SGAC_CORS_ORIGENES` (por defecto `http://localhost:4200`) |
| Salud | `curl -fsS http://127.0.0.1:8080/actuator/health`; `start_period` de 40 s |
| Dependencias | `keycloak` con `condition: service_healthy`. Postulaciones y Notificaciones no se exigen: si faltan, el gateway responde 503 |
| Reinicio | `restart: unless-stopped` (una sola instancia, ADR-006) |
| Secretos | Ninguno. El gateway no recibe claves de bases ni de Keycloak |

Fragmento de Compose propuesto:

```yaml
  gateway:
    build: ./gateway
    environment:
      SGAC_ISSUER_EXTERNO: "${SGAC_ISSUER_EXTERNO:?Define SGAC_ISSUER_EXTERNO}"
      SGAC_JWKS_INTERNO: "${SGAC_JWKS_INTERNO:?Define SGAC_JWKS_INTERNO}"
    ports:
      - "${GATEWAY_PUERTO_HOST:-8080}:8080"
    depends_on:
      keycloak:
        condition: service_healthy
    healthcheck:
      test: ["CMD", "curl", "-fsS", "http://127.0.0.1:8080/actuator/health"]
      interval: 10s
      timeout: 3s
      retries: 10
      start_period: 40s
    restart: unless-stopped
    networks: [servicios]
```

## Pruebas

Con Java 21 en la carpeta `gateway/`:

```sh
./mvnw test          # Linux o macOS
.\mvnw.cmd test      # PowerShell
```

Las pruebas no necesitan Docker ni Keycloak. Comprueban: 401 sin token y con un token mal formado, 503 en menos de 3 s con el servicio caído, 429 con `Retry-After` al agotar la cuota, 403 en una ruta no declarada y la salud pública.

## Verificación con Docker (2026-12-04)

Se levantaron el gateway, Keycloak 26.8.2 con el realm de `infra/keycloak/`, Postulaciones de la rama `feat/E2-63-postulaciones`, RabbitMQ y dos PostgreSQL 17.7, con un `.env` local de claves aleatorias que no se guardó. Notificaciones no se levantó.

| Comprobación | Resultado |
| --- | --- |
| Token de `coordinador.prueba` pedido por `/auth/realms/sgac/protocol/openid-connect/token` | 200; `iss` = `http://localhost:8080/auth/realms/sgac`, rol `coordinador`, `expires_in` 300 y `refresh_expires_in` 1800 |
| Contraseña incorrecta | 400 desde Keycloak |
| `GET /api/v1/convocatorias` sin token | 401 `application/problem+json` con `WWW-Authenticate: Bearer` |
| Token con la firma alterada | 401 |
| `GET` y `POST /api/v1/convocatorias` como coordinador | 200 y 201 con `Location` |
| `POST /api/v1/postulaciones` como estudiante | 201, estado `ENVIADA` y validación `PENDIENTE` |
| `POST /api/v1/convocatorias` como estudiante | 403, decidido por Postulaciones |
| `GET /api/v1/notificaciones` con el servicio ausente | 503 `problem+json` en unos 1,9 s; con el disyuntor abierto, en unos 20 ms |
| Ráfaga por encima de la cuota | 429 con `Retry-After: 1` |
| Keycloak detenido | Un token vigente sigue obteniendo 200 (claves en caché); `/auth/**` responde 503 en unos 0,5 s |
| Conexión directa a `localhost:8081` | Rechazada: Postulaciones no publica su puerto |

Tras recuperar un servicio, el disyuntor sigue abierto hasta 30 s y responde 503 en ese lapso; es el comportamiento configurado, no una falla. La resolución de nombres se limita a 500 ms porque el DNS de Docker tarda unos 4 s en responder por un contenedor que no existe, y eso superaba la espera de 3 s.

## Verificación con los ocho contenedores (2026-12-05)

Se clonó el repositorio en una carpeta limpia, se tomó la rama `integracion/E2-revision` y se añadió Notificaciones de la rama `feat/E2-48-notificaciones`, con su servicio en Compose según la ficha de su README. El `.env` tuvo claves aleatorias y no se guardó. Los ocho contenedores quedaron `healthy` y solo el gateway publicó un puerto (`127.0.0.1:8080`).

| Comprobación | Resultado |
| --- | --- |
| `GET /api/v1/convocatorias` y `GET /api/v1/notificaciones` sin token | 401 `problem+json` |
| Coordinador crea una convocatoria; estudiante intenta crearla | 201 con `Location`; 403 |
| Estudiante postula; repite la postulación | 201 (`ENVIADA`, `PENDIENTE`); 409 |
| `GET /api/v1/notificaciones` del estudiante | 200 con un aviso de su postulación; el coordinador no lo ve |
| El mismo evento publicado dos veces | Un solo aviso |
| Mensaje mal formado | Termina en `notificaciones.avisos.dlq` |
| Notificaciones detenido | 503 `problem+json` en 1,86 s; las rutas de Postulaciones siguen en 200 y el evento nuevo espera en la cola |
| Notificaciones reiniciado | El aviso pendiente se registra |
| Resolución de nombres | Postulaciones solo resuelve `bd-postulaciones` y Notificaciones solo `bd-notificaciones` |

El token se aceptó en el gateway y en los dos servicios. Para que la imagen de Notificaciones compile desde un clon hecho en Windows, `src/notificaciones/` necesita un `.gitattributes` que mantenga `mvnw` con fin de línea LF, como ya tienen `gateway/` y `src/postulaciones/`.
