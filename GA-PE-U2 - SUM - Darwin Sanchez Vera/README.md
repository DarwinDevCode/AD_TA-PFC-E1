# GA-PE-U2 — Arquitectura, API y contenerización de Evaluación y actas

Práctica experimental de la Unidad 2 de Aplicaciones Distribuidas (UTEQ). El equipo implementa y contenedoriza el microservicio **Evaluación y actas** del PFC BCCP, sistema de gestión de documentos de pre-sustentaciones. El trabajo parte del contrato OpenAPI de [GA-TL-03](https://github.com/jcedenoi4/FORM-TL-03) y de la vista de componentes de [GA-TL-02](https://github.com/jcedenoi4/FORM-TL-02/blob/main/docs/taller/secciones/pfc_cedeno.tex).

## Integrantes

- CEDEÑO INTRIAGO JILMAR JESUS
- MENDOZA BERMELLO ANGELLO AGUSTIN
- SANCHEZ VERA DARWIN JOEL
- ZAMBRANO TRIVIÑO LEONEL LEONIDAS

## Estructura

La práctica se entrega dentro del repositorio del PFC SGAC, en la carpeta `GA-PE-U2 - SUM - Darwin Sanchez Vera/`. Esa carpeta es la raíz de la actividad: las rutas de la consigna (`/src`, `/docs`, etc.) son relativas a ella y no se mezclan con el código del SGAC. Los comandos de este documento se ejecutan desde esta carpeta:

```powershell
Set-Location "GA-PE-U2 - SUM - Darwin Sanchez Vera"
```

| Ruta | Contenido |
| --- | --- |
| `src/` | Código del microservicio (Spring Boot 3.5, Java 21), `Dockerfile` y `.dockerignore`. |
| `experimentos/` | Scripts de apoyo y de los experimentos. |
| `docs/api/` | Contrato `openapi.yaml` de GA-TL-03 y su colección de Postman, actualizada con pruebas. |
| `gateway/` | Configuración de Nginx, punto de entrada y balanceador del microservicio. |
| `docker-compose.yml` | Despliegue del microservicio, su base de datos, el gateway y Portainer. |
| `.env.example` | Variables de configuración con valores ilustrativos. |
| `BITACORA.md` | Registro de las sesiones del equipo. |

## Endpoints implementados

| Método | Ruta | Operación del contrato | Códigos |
| --- | --- | --- | --- |
| `GET` | `/api/v1/evaluaciones` | `listarEvaluaciones` | 200, 400, 401, 404, 500 |
| `POST` | `/api/v1/evaluaciones` | `registrarEvaluacion` | 201, 400, 401, 404, 409, 500 |
| `GET` | `/api/v1/evaluaciones/{evaluacionId}` | `consultarEvaluacion` | 200, 400, 401, 404, 500 |
| `PATCH` | `/api/v1/evaluaciones/{evaluacionId}` | `corregirEvaluacion` | 200, 400, 401, 404, 500 |

`POST /api/v1/actas` no forma parte de esta práctica: requiere la nota de Titulación II, los datos del estudiante y el almacenamiento del PDF en MinIO, que pertenecen a otros servicios del PFC.

Todas las rutas exigen un JWT `Bearer` firmado con HS256. El servicio comprueba la firma, el emisor (`JWT_EMISOR`), la vigencia y que `sub` sea el UUID del docente. Un docente solo ve y registra evaluaciones de los expedientes donde integra el tribunal. En el PFC esa asignación llega con el evento `FechaAsignada` de Cronograma; en esta práctica la tabla `tribunal_asignado` se carga con la migración `V2__tribunal_sintetico.sql`, que usa los identificadores de los ejemplos del contrato. Los errores siguen el esquema `Error` del contrato (`codigo`, `mensaje` y `detalles`).

## Requisitos

- Docker Engine o Docker Desktop con Docker Compose v2.
- Java 21, solo para ejecutar las pruebas fuera de Docker.
- Python 3.12 para los scripts de `experimentos/`.

## Configuración

Copia el archivo de ejemplo y reemplaza los valores ilustrativos:

```powershell
Copy-Item .env.example .env
```

| Variable | Uso |
| --- | --- |
| `BD_NOMBRE`, `BD_USUARIO`, `BD_CLAVE` | Base PostgreSQL del microservicio. |
| `JWT_EMISOR` | Valor esperado en el claim `iss` del token. |
| `JWT_SECRETO` | Clave HS256 compartida con el emisor de tokens; mínimo 32 bytes. |
| `GATEWAY_PUERTO`, `PORTAINER_PUERTO` | Puertos del equipo anfitrión para el gateway (8080) y Portainer (9443). |

Fuera de Docker, el servicio también lee `BD_HOST` y `BD_PUERTO` (por defecto `localhost` y `5432`). El archivo `.env` está excluido del control de versiones.

## Levantar el sistema

```powershell
docker compose up -d --build --wait
docker compose ps
```

`--wait` termina cuando los servicios con verificación de salud están `healthy`. Compose crea estos contenedores:

| Servicio | Imagen | Función | Acceso desde el anfitrión |
| --- | --- | --- | --- |
| `bd-evaluaciones` | `postgres:17.9-alpine3.22` | Base de datos del microservicio, en el volumen `datos-evaluaciones`. | Ninguno |
| `evaluaciones` | `bccp/evaluaciones:1.0.0` | Microservicio Evaluación y actas. Arranca cuando la base está `healthy`. | Ninguno |
| `gateway` | `nginx:1.30.3-alpine` | Punto de entrada en el puerto del contrato; reparte las solicitudes entre las réplicas. | `http://localhost:8080` |
| `portainer` | `portainer/portainer-ce:2.39.2` | Monitoreo de contenedores, con sus datos en `datos-portainer`. | `https://localhost:9443` |

La red `datos` es interna: solo comunica el microservicio con su base. La red `frontal` une el gateway con el microservicio, y `monitoreo` aísla Portainer. Todos los servicios usan `restart: unless-stopped`. Nginx resuelve de nuevo el nombre `evaluaciones` cada 5 segundos, por lo que incorpora las réplicas creadas con `docker compose up -d --scale evaluaciones=3` y agrega la cabecera `X-Replica` con la réplica que atendió. El JWT lo valida el microservicio, no el gateway.

Para detener el sistema sin perder datos usa `docker compose down`. `docker compose down -v` también elimina los volúmenes, con la base de datos y la configuración de Portainer.

### Portainer

Abre `https://localhost:9443` y acepta el certificado autofirmado. En el primer acceso, crea el usuario administrador. Por seguridad, Portainer bloquea esa pantalla si pasan cinco minutos desde su arranque sin crear el usuario; en ese caso ejecuta `docker compose restart portainer` y vuelve a abrirla. Después elige el entorno local para ver los contenedores, redes y volúmenes del proyecto `ga-pe-u2`.

## Pruebas del microservicio

Las pruebas de integración levantan un PostgreSQL desechable con Testcontainers, por lo que Docker debe estar activo:

```powershell
Push-Location src; .\mvnw.cmd test; Pop-Location
```

En Linux o macOS: `cd src && ./mvnw test`.

## Imagen del microservicio

```powershell
docker build -t bccp/evaluaciones:1.0.0 src
```

El `Dockerfile` compila en una etapa con el JDK y ejecuta en otra con el JRE, ambas con `eclipse-temurin` en versión fija. Copia primero `pom.xml` y el Maven Wrapper para reutilizar en caché las dependencias, ejecuta el servicio con un usuario sin privilegios y define un `HEALTHCHECK` sobre `/actuator/health`.

## Token de prueba

```powershell
python experimentos/generar_token.py --docente b225776d-02a5-425e-abbf-8309281ba809
```

El script lee `JWT_SECRETO` y `JWT_EMISOR` del archivo `.env` y emite un token con vigencia de 60 minutos. Los docentes del tribunal sintético son `b225776d-02a5-425e-abbf-8309281ba809`, `6d1c9f34-7e2a-4b58-9c0d-3f8a1e5b2c47` y `c4a7e2b9-1d6f-4a83-b5c2-8e9d0f3a6b71`, asignados al expediente `4c21d58c-28f1-46c5-a0d5-9147a9f44c71`.

## Pruebas con Postman

La colección `docs/api/evaluacion-actas.postman_collection.json` conserva las solicitudes y ejemplos de GA-TL-03 y agrega pruebas automáticas de códigos de estado y de la estructura de las respuestas según el contrato. La carpeta **GA-PE-U2 · Evaluaciones** se ejecuta en orden: acceso sin token, registro, registro duplicado, calificación fuera de rango, consulta, consulta sin integrar el tribunal, corrección y listado. **Generar acta** se conserva aparte porque no se implementa en esta práctica.

1. Importa la colección y el entorno `docs/api/evaluacion-actas.postman_environment.json`.
2. Con el sistema levantado, genera los dos tokens y cópialos en las variables `token` y `token_ajeno` del entorno:

   ```powershell
   python experimentos/generar_token.py --docente b225776d-02a5-425e-abbf-8309281ba809
   python experimentos/generar_token.py --docente 9a1d3c55-0b7e-4f21-8c6d-2e4f6a8b0c13
   ```

   `token` corresponde al docente de la variable `docente_id`; `token_ajeno`, a un docente que no integra el tribunal.
3. Ejecuta la carpeta **GA-PE-U2 · Evaluaciones** con el Collection Runner.

La misma ejecución con Newman, sin instalar Postman:

```powershell
$token = python experimentos/generar_token.py
$ajeno = python experimentos/generar_token.py --docente 9a1d3c55-0b7e-4f21-8c6d-2e4f6a8b0c13
docker run --rm --network ga-pe-u2_frontal -v "${PWD}/docs/api:/etc/newman:ro" postman/newman:6.1.3-alpine run evaluacion-actas.postman_collection.json -e evaluacion-actas.postman_environment.json --folder "GA-PE-U2 · Evaluaciones" --env-var base_url=http://gateway:8080 --env-var "token=$token" --env-var "token_ajeno=$ajeno"
```

Cada docente puede registrar una sola evaluación por expediente, así que una segunda ejecución con el mismo docente obtiene 409 en el registro. Para repetirla, cambia `docente_id` por otro docente del tribunal sintético y genera su token con `--docente`, o vuelve a crear la base con `docker compose down -v` y `docker compose up -d --wait`.
