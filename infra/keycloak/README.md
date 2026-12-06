# Keycloak · proveedor de identidad del SGAC

Keycloak 26.8.2 emite los JWT del SGAC (ADR-006). `realm-sgac.json` define el realm `sgac` y no contiene contraseñas ni secretos.

| Elemento | Contenido |
| --- | --- |
| Roles de realm | `estudiante`, `docente`, `coordinador`, `comision`, `decano`, `administrador` |
| Cliente `sgac-web` | Público, flujo de código con PKCE S256 y redirección a `http://localhost:4200/*`. Es el diseño para Angular; la PoC no lo usa |
| Cliente `sgac-pruebas` | Público, solo concesión directa (*password grant*). Solo para la PoC local |
| Usuarios de prueba | `estudiante.prueba` (rol `estudiante`) y `coordinador.prueba` (rol `coordinador`), con datos ficticios |
| Tokens | Acceso: 5 min. Sesión: 30 min sin uso y 10 h como máximo; el *refresh token* vale mientras la sesión esté activa |
| Protección | Bloqueo temporal tras 5 intentos fallidos de inicio de sesión |

## Contraseña de los usuarios de prueba

La importación del realm sustituye `${PRUEBAS_CLAVE_USUARIOS}` por el valor de esa variable de entorno del contenedor. Por eso no hace falta un script de inicialización. La sustitución se comprobó con Keycloak 26.8.2 y PostgreSQL 17.7: con la variable definida en el contenedor, los dos usuarios obtienen un token a través del gateway. El 5 de diciembre, con los ocho contenedores de la PoC, ese token se aceptó en el gateway, en Postulaciones y en Notificaciones (`gateway/README.md`). Compose debe exigir la variable (`${PRUEBAS_CLAVE_USUARIOS:?...}`) para que Keycloak no arranque sin ella.

La importación (`--import-realm`) solo crea el realm si no existe en `bd-identidad`. Para volver a importarlo después de cambiar el JSON, se elimina el volumen de la base: `docker compose down -v`.

## Ficha del contenedor `keycloak`

| Campo | Valor |
| --- | --- |
| Imagen | `quay.io/keycloak/keycloak:26.8.2` |
| Comando | `start --import-realm` |
| Puertos | 8080 (HTTP) y 9000 (gestión y salud). No se publican: se entra por el gateway en `/auth/**` |
| Red | `servicios` y `datos-identidad` |
| Base | `bd-identidad` (PostgreSQL, base `identidad`) |
| Volumen | `./infra/keycloak/realm-sgac.json:/opt/keycloak/data/import/realm-sgac.json:ro` |
| Salud | `GET /auth/health/ready` en el puerto 9000. La imagen no trae `curl`; se usa `/dev/tcp` de bash |
| Dependencias | `bd-identidad` con `condition: service_healthy` |

| Variable del contenedor | Valor |
| --- | --- |
| `KC_DB` | `postgres` |
| `KC_DB_URL` | `jdbc:postgresql://bd-identidad:5432/identidad` |
| `KC_DB_USERNAME`, `KC_DB_PASSWORD` | `${BD_IDENTIDAD_USUARIO}`, `${BD_IDENTIDAD_CLAVE}` |
| `KC_BOOTSTRAP_ADMIN_USERNAME`, `KC_BOOTSTRAP_ADMIN_PASSWORD` | `${KC_ADMIN_USUARIO}`, `${KC_ADMIN_CLAVE}` |
| `KC_HTTP_ENABLED` | `true` (la PoC es local; TLS se termina en el gateway en el despliegue, RNF-08) |
| `KC_HTTP_RELATIVE_PATH` | `/auth` |
| `KC_HOSTNAME` | `http://localhost:${GATEWAY_PUERTO_HOST}/auth` |
| `KC_HOSTNAME_BACKCHANNEL_DYNAMIC` | `true` (el JWKS se pide por la red interna) |
| `KC_HEALTH_ENABLED` | `true` |
| `PRUEBAS_CLAVE_USUARIOS` | `${PRUEBAS_CLAVE_USUARIOS}` |

Con `KC_HOSTNAME` así, el emisor de los tokens es `http://localhost:${GATEWAY_PUERTO_HOST}/auth/realms/sgac`, que debe coincidir con `SGAC_ISSUER_EXTERNO`.

Fragmento de Compose propuesto:

```yaml
  keycloak:
    image: quay.io/keycloak/keycloak:26.8.2
    command: ["start", "--import-realm"]
    environment:
      KC_DB: postgres
      KC_DB_URL: jdbc:postgresql://bd-identidad:5432/identidad
      KC_DB_USERNAME: "${BD_IDENTIDAD_USUARIO:?Define BD_IDENTIDAD_USUARIO}"
      KC_DB_PASSWORD: "${BD_IDENTIDAD_CLAVE:?Define BD_IDENTIDAD_CLAVE}"
      KC_BOOTSTRAP_ADMIN_USERNAME: "${KC_ADMIN_USUARIO:?Define KC_ADMIN_USUARIO}"
      KC_BOOTSTRAP_ADMIN_PASSWORD: "${KC_ADMIN_CLAVE:?Define KC_ADMIN_CLAVE}"
      KC_HTTP_ENABLED: "true"
      KC_HTTP_RELATIVE_PATH: /auth
      KC_HOSTNAME: "http://localhost:${GATEWAY_PUERTO_HOST:-8080}/auth"
      KC_HOSTNAME_BACKCHANNEL_DYNAMIC: "true"
      KC_HEALTH_ENABLED: "true"
      PRUEBAS_CLAVE_USUARIOS: "${PRUEBAS_CLAVE_USUARIOS:?Define PRUEBAS_CLAVE_USUARIOS}"
    volumes:
      - ./infra/keycloak/realm-sgac.json:/opt/keycloak/data/import/realm-sgac.json:ro
    depends_on:
      bd-identidad:
        condition: service_healthy
    healthcheck:
      test: ["CMD-SHELL", "exec 3<>/dev/tcp/127.0.0.1/9000 && printf 'GET /auth/health/ready HTTP/1.1\\r\\nHost: localhost\\r\\nConnection: close\\r\\n\\r\\n' >&3 && grep -q '\"status\": \"UP\"' <&3"]
      interval: 10s
      timeout: 5s
      retries: 15
      start_period: 60s
    networks: [servicios, datos-identidad]
```

## Obtener un token por el gateway

PowerShell:

```powershell
$token = (Invoke-RestMethod -Method Post -Uri http://localhost:8080/auth/realms/sgac/protocol/openid-connect/token -Body @{ grant_type = 'password'; client_id = 'sgac-pruebas'; username = 'coordinador.prueba'; password = $env:PRUEBAS_CLAVE_USUARIOS }).access_token
```

Linux:

```sh
token=$(curl -s -X POST http://localhost:8080/auth/realms/sgac/protocol/openid-connect/token \
  -d grant_type=password -d client_id=sgac-pruebas -d username=coordinador.prueba \
  --data-urlencode "password=$PRUEBAS_CLAVE_USUARIOS" | jq -r .access_token)
```
