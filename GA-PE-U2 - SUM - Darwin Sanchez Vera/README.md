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
| `docs/api/` | Contrato `openapi.yaml` y colección de Postman de GA-TL-03. |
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

Fuera de Docker, el servicio también lee `BD_HOST` y `BD_PUERTO` (por defecto `localhost` y `5432`). El archivo `.env` está excluido del control de versiones.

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
