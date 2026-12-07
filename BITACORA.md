# Bitácora de trabajo

## Formato de cada entrada

Cada sesión se documenta con los siguientes campos:

- **Fecha:** dd-mm-aaaa.
- **Integrantes presentes:** nombres de quienes participaron.
- **Medio:** presencial o plataforma utilizada, según lo ocurrido.
- **Decisiones tomadas:** acuerdos reales de esa sesión.
- **Problemas resueltos:** dificultades que efectivamente se solucionaron.

Solo se registran hechos confirmados. Cuando no existe constancia de una incidencia o problema resuelto, se indica expresamente que no fue documentado. Los avances individuales se identifican como tales; no se presentan como reuniones grupales.

## Sesión del 19-11-2026

- **Fecha:** 19-11-2026.
- **Integrantes presentes:** SANCHEZ VERA DARWIN JOEL, MUÑOZ VERA MELANIE MICHELLE y QUINTERO RICO LUIS DAVID.
- **Medio:** Discord.
- **Decisiones tomadas:** Se fijaron las reglas de trabajo del repositorio: una rama por issue, commits con el formato `tipo(alcance): descripcion` e integración mediante pull request con plantilla. Se acordaron la estructura de carpetas, el índice y la plantilla de los ADR, las convenciones de los diagramas C4 en draw.io y los criterios para las fotos de las sesiones de diseño.
- **Problemas resueltos:** No se documentaron incidencias ni soluciones específicas para esta sesión en el registro disponible.

> **Nota:** Los datos de esta sesión se completaron el 06-12-2026 con la confirmación de Darwin. Las decisiones coinciden con los commits de ese día (`d819b5f` a `7e815bb` de Darwin y `1eb39b9`, `6acb89a` y `d7e8a12` de Melanie, integrados con la PR #2).

## Entrevista de levantamiento — 21-11-2026

- **Fecha:** 21-11-2026.
- **Integrantes presentes:** MUÑOZ VERA MELANIE MICHELLE y SANCHEZ VERA DARWIN JOEL, con KHRIZ ALEXANDER CORONEL GOMEZ (Ayudante de Cátedra) como entrevistado. QUINTERO RICO LUIS DAVID figura en el acta como responsable de documentación.
- **Medio:** Discord.
- **Decisiones tomadas:** Se tomaron como escenarios iniciales de diseño 350 postulaciones por convocatoria y pruebas con 50 y 100 usuarios simultáneos, sin respaldo estadístico institucional.
- **Problemas resueltos:** No se documentaron incidencias ni soluciones específicas para esta sesión en el registro disponible.

> **Nota:** Entrada tomada del acta `evidencias/levantamiento/acta-entrevista-2026-11-21.md`.

## Avance individual de documentación — 22-11-2026

- **Fecha:** 22-11-2026.
- **Integrantes presentes:** QUINTERO RICO LUIS DAVID (trabajo individual de documentación; no fue una sesión grupal).
- **Medio:** Trabajo individual con archivos del repositorio y GitHub.
- **Decisiones tomadas:** Organizar la documentación del SGAC en el README, la bitácora y el documento LaTeX; preparar el guion y el acta de levantamiento; separar las metas técnicas propuestas de los datos pendientes de validación. Se prepararon borradores de contexto, objetivos, requisitos funcionales y secciones de planificación para su incorporación mediante commits separados.
- **Problemas resueltos:** Se estableció una estructura común para compilar el informe y se prepararon versiones Markdown, LaTeX y PDF del acta, con espacio de firma en blanco y sin atribuir respuestas no verificadas al entrevistado.

> **Nota:** Esta entrada registra avances documentales individuales; no acredita por sí sola una reunión del equipo, la aprobación del entrevistado ni la integración de todos los borradores en `main`.

## Sesión H0 — 02-12-2026

- **Fecha:** 02-12-2026.
- **Integrantes presentes:** SANCHEZ VERA DARWIN JOEL, MUÑOZ VERA MELANIE MICHELLE y QUINTERO RICO LUIS DAVID.
- **Medio:** Discord.
- **Decisiones tomadas:** Se revisó la propuesta técnica común de E2, basada en el diseño de FORM-TL-02: cinco servicios por capacidad con base de datos propia, Elegibilidad sin exposición en el gateway, Keycloak como emisor de los JWT, errores en formato RFC 9457 y el evento `postulacion.estado-cambiado`. Se repartieron las tareas de E2 por rol.
- **Problemas resueltos:** No se documentaron incidencias ni soluciones específicas para esta sesión en el registro disponible.

> **Nota:** El acuerdo técnico quedó escrito y cerrado el 04-12-2026 (`docs/acuerdos/acuerdo-tecnico-e2.md`). Darwin dibujó el bosquejo a mano el 05-12-2026 a partir de lo acordado (`evidencias/sesiones-diseno/`).

## Sesión H1 — 03-12-2026

- **Fecha:** 03-12-2026.
- **Integrantes presentes:** SANCHEZ VERA DARWIN JOEL, MUÑOZ VERA MELANIE MICHELLE y QUINTERO RICO LUIS DAVID.
- **Medio:** Discord.
- **Decisiones tomadas:** Se tomó como base el contrato provisional de las operaciones de la PoC y el esquema del evento, que Luis subió ese día. Se acordó que el emisor externo y la URL interna de JWKS de Keycloak se fijarían en el acuerdo técnico.
- **Problemas resueltos:** No se documentaron incidencias ni soluciones específicas para esta sesión en el registro disponible.

## Sesión H2 — 04-12-2026

- **Fecha:** 04-12-2026.
- **Integrantes presentes:** SANCHEZ VERA DARWIN JOEL, MUÑOZ VERA MELANIE MICHELLE y QUINTERO RICO LUIS DAVID.
- **Medio:** Discord.
- **Decisiones tomadas:** Se revisó la infraestructura en Compose: un contenedor de PostgreSQL por servicio en redes internas, RabbitMQ y el gateway como único puerto publicado. Quedaron fijadas en el acuerdo técnico las versiones (Spring Boot 3.5.9, Spring Cloud 2025.0.3, PostgreSQL 17.7, RabbitMQ 4.2.2 y Keycloak 26.8.2), el emisor `http://localhost:8080/auth/realms/sgac` y la respuesta a las cuatro observaciones de la revisión de FORM-TL-02.
- **Problemas resueltos:** No se documentaron incidencias ni soluciones específicas para esta sesión en el registro disponible.

## Avance individual de E2 (Darwin) — 04-12-2026

- **Fecha:** 04-12-2026.
- **Integrantes presentes:** SANCHEZ VERA DARWIN JOEL (trabajo individual; no fue una sesión grupal).
- **Medio:** Trabajo individual con el repositorio, Docker y GitHub.
- **Decisiones tomadas:** Se publicó el acuerdo técnico y se implementaron el realm `sgac` de Keycloak con sus roles y usuarios de prueba y el API Gateway con validación del JWT, cuota de solicitudes, disyuntor y seis pruebas. Se agregaron ADR-003, ADR-006 y ADR-007, el C4 de nivel 3 y las secciones 11, 17, 18, 19, 22 y 26 (commits `dc33567` a `b67f128`).
- **Problemas resueltos:** Las claves de los usuarios de prueba se leen de una variable de entorno al importar el realm, de modo que el repositorio no contiene ninguna contraseña.

## Avance individual de E2 (Darwin) — 05-12-2026

- **Fecha:** 05-12-2026.
- **Integrantes presentes:** SANCHEZ VERA DARWIN JOEL (trabajo individual; no fue una sesión grupal).
- **Medio:** Trabajo individual con el repositorio, Docker y GitHub.
- **Decisiones tomadas:** Se verificó la PoC con ocho contenedores a través del gateway: 401 sin token, 200 con token, 403 por rol, aviso recibido por Notificaciones, evento duplicado sin segundo aviso, DLQ y 503 con un servicio detenido (`b961d3d`). Se tomaron las capturas e2-04 y e2-06 y se subió el bosquejo de H0. Se agregaron la tabla de aportes de E2 y el párrafo de IA de Darwin. Se integró la PR #79, que cerró los issues #70 a #78, y se aprobaron las PR #64, #65 y #66.
- **Problemas resueltos:** A partir de la revisión de Luis en la PR #79 se limitaron los reintentos del gateway a 502, 503 y 504 y se corrigió el volumen de una referencia (`f713057`).

## Avance individual de E2 — 06-12-2026

- **Fecha:** 06-12-2026.
- **Integrantes presentes:** Trabajo individual del responsable de documentación; no constituye sesión grupal.
- **Medio:** CachyOS, terminal, Docker Compose y GitHub.
- **Decisiones tomadas:** Validar el contrato OpenAPI ampliado, ejecutar la PoC y registrar evidencias individuales de la consulta de Notificaciones. Se grabó el segmento individual y se registraron las dos capturas en el PR #82.
- **Problemas resueltos:** Tras actualizar el sistema y reiniciar Docker, se levantaron ocho contenedores saludables. Se validó el contrato con openapi-spec-validator y se ejecutó el script de aceptación. Se renovó el JWT para consultar avisos y se observó el estado ENVIADO_SIMULADO.

Las entradas H0, H1 y H2 se documentan con la información de asistencia y decisiones aportada por Darwin. Los commits, el acuerdo técnico y los artefactos del repositorio permiten rastrear los resultados técnicos descritos, aunque no sustituyen un registro literal de cada intervención. No se atribuyen problemas adicionales cuando no existe constancia de ellos.

## Avance individual de documentación (Luis) — 03-12-2026

- **Fecha:** 03-12-2026.
- **Integrantes:** QUINTERO RICO LUIS DAVID (trabajo individual).
- **Medio:** Repositorio Git y GitHub.
- **Trabajo realizado:** Se definió el esquema provisional del evento `postulacion.estado-cambiado`, limitado al alta de una postulación con estado ENVIADA y validación PENDIENTE. Se registró en el commit `2ff969a`.
- **Resultado:** Se incorporó el contrato JSON inicial y su ejemplo sintético.

## Avance individual de documentación (Luis) — 04-12-2026

- **Fecha:** 04-12-2026.
- **Integrantes:** QUINTERO RICO LUIS DAVID (trabajo individual).
- **Medio:** Repositorio Git y GitHub.
- **Trabajo realizado:** Se amplió la guía de contratos y validación, alineándola con el acuerdo técnico E2. Se desarrolló el ADR-004 y las secciones de comunicación REST y asincrónica.
- **Resultado:** Quedaron documentados el esquema del evento, el flujo de publicación y consumo, las reglas de idempotencia y los límites de la PoC. Cambios registrados en los commits `608360c` y `4b62442`.

## Avance individual de documentación (Luis) — 06-12-2026

- **Fecha:** 06-12-2026.
- **Integrantes:** QUINTERO RICO LUIS DAVID (trabajo individual).
- **Medio:** CachyOS, terminal, Docker Compose y GitHub.
- **Trabajo realizado:** Se validó OpenAPI con `openapi-spec-validator`, se ejecutó el script de aceptación de la PoC, se documentaron los resultados observados y se incorporaron las capturas individuales. Se preparó la integración del informe E2 y la declaración de uso de IA.
- **Resultado:** Se registraron las respuestas HTTP observadas (401, 200, 201, 404, 409 y 422), la consulta de la notificación con estado `ENVIADO_SIMULADO` y la disponibilidad de ocho contenedores saludables. Los cambios documentales constan en los commits `5a2bfdf`, `39eb225` y `07ee4b5`.
