# ADR-007: Cambio de stack a Spring Boot, Angular y PostgreSQL por servicio

> **Origen.** Repositorio FORM-TL-02, `docs/adr/ADR-004-darwin-cambio-de-stack.md`, 28-11-2026, donde era el ADR-004 del SGAC. Se trae con la numeración del enunciado de E2: las referencias al ADR-003 del taller apuntan ahora a ADR-006. Esta versión añade las versiones fijadas en el acuerdo técnico de E2. Modifica el punto 3 («Implementación del esqueleto») de ADR-002; el resto de ADR-002 y todo ADR-001 siguen vigentes.

## Estado

Aceptado

## Fecha

2026-11-28 (taller); actualizado el 2026-12-04

## Responsable

SANCHEZ VERA DARWIN JOEL (Arquitecto)

## Contexto

ADR-002 fijó Python 3.12 con FastAPI para el esqueleto de E1. Postulaciones guarda sus datos en SQLite y Elegibilidad no tiene datos propios. El stack de E2 debe permitir:

- una base de datos independiente por servicio, sin bases compartidas (ADR-001 y ADR-003);
- varios servicios escribiendo a la vez durante el pico de inscripción (RNF-02, 100 usuarios simultáneos). SQLite es un archivo local con un solo escritor a la vez y no se ejecuta como servidor separado del servicio;
- respaldos completos cada 24 h y restauración en 4 h o menos (RNF-05);
- 0 dependencias obligatorias de licencia pagada (RNF-12) y despliegue en la infraestructura de la UTEQ;
- un gateway con autenticación JWT y limitación de solicitudes (ADR-006).

## Opciones consideradas

### Opción A: mantener Python + FastAPI y sustituir SQLite por PostgreSQL

- Ventajas: se conserva el código del esqueleto y sus pruebas.
- Desventajas: el gateway y la seguridad JWT habría que armarlos con otras piezas, sin un modelo común con los servicios.

### Opción B: Spring Boot para los servicios y el gateway, Angular para la web y PostgreSQL por servicio

- Ventajas:
  - Spring Cloud Gateway, Spring Security (Resource Server), Spring Data JPA y Spring AMQP cubren el gateway, el JWT, los repositorios y RabbitMQ con un solo modelo de programación.
  - PostgreSQL ofrece concurrencia de escritura, transacciones para el patrón outbox y herramientas de respaldo (`pg_dump`).
  - Todas las licencias son libres (Apache 2.0, MIT y PostgreSQL License).
- Desventajas: hay que reescribir los servicios A y B. Los contenedores de la JVM usan más memoria que los de Python.

### Opción C: Node.js (NestJS) y PostgreSQL

- Ventajas: un solo lenguaje con Angular (TypeScript).
- Desventajas: el gateway requeriría otra pieza y el equipo tendría que aprender otro marco de servidor.

## Decisión tomada

Se adopta la opción B:

| Capa | Tecnología | Versión fijada en E2 |
| --- | --- | --- |
| Servicios y gateway | Spring Boot con Java 21 (LTS) y Maven Wrapper | Spring Boot 3.5.9, Spring Cloud 2025.0.3, Maven 3.9.11 |
| Cliente web | Angular, servido por Nginx | Se fija al crear el cliente |
| Cliente móvil | Ionic + Angular + Capacitor (ADR-006) | Se fija al crear el cliente |
| Datos | Un PostgreSQL por servicio, cada uno con su usuario | `postgres:17.7` |
| Mensajería | RabbitMQ (sin cambios respecto de ADR-002) | `rabbitmq:4.2.2-management` |
| Identidad | Keycloak (ADR-006) | `quay.io/keycloak/keycloak:26.8.2` |

Spring Cloud 2025.0.x es el tren compatible con Spring Boot 3.5.x. Los tres proyectos de la PoC (`gateway/`, `src/postulaciones/` y `src/notificaciones/`) usan las mismas versiones.

Se conservan los contratos de E1:

- `src/contrato/elegibilidad-v1.yaml` (I-05, versión 1.0.0) y `src/contrato/sga-simulado-v1.yaml` (I-06) no cambian. La reescritura de Elegibilidad debe cumplirlos para reutilizar los casos SA-01 a SA-11.
- El SGA simulado representa un sistema externo y no forma parte del SGAC. Puede seguir en Python con FastAPI mientras respete su contrato.

## Consecuencias

- Positivas:
  - Un solo stack para el gateway, los servicios, la seguridad y la mensajería, todo sin licencias de pago (RNF-12).
  - Una base por servicio permite desplegar, escalar y respaldar cada servicio por separado (RNF-05, RNF-11).
  - El outbox de ADR-002 se implementa con transacciones de PostgreSQL.
- Negativas:
  - **Elegibilidad y Postulaciones deben reescribirse en Spring Boot.** Postulaciones ya se reescribió para la PoC de E2 (`src/postulaciones/`); Elegibilidad se reescribe en la Semana 7 y, hasta entonces, se conserva la versión en Python. Las pruebas en Python de `src/servicio-*/tests` dejan de aplicarse al código nuevo; los casos de `src/pruebas/` se conservan como especificación.
  - La medición de RNF-01 y RNF-04 hecha sobre el esqueleto en Python debe repetirse sobre la implementación nueva.
  - Aumenta el consumo de memoria por contenedor, que hay que contrastar con los recursos de la UTEQ.
  - El equipo necesita tiempo para aprender Spring Cloud Gateway y Spring Security dentro de su dedicación semanal.

## Requisitos relacionados

RF-01 a RF-12 (todos se implementan sobre el nuevo stack); RNF-01, RNF-02, RNF-04, RNF-05, RNF-11, RNF-12.

## Referencias

1. ADR-002, punto 3: `docs/adr/ADR-002-mecanismo-de-comunicacion.md`.
2. Contratos de E1: `src/contrato/`.
3. ADR-006 (gateway e identidad): `docs/adr/ADR-006-api-gateway-e-identidad.md`.
4. Acuerdo técnico de E2: `docs/acuerdos/acuerdo-tecnico-e2.md`.
