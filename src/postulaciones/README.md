# Postulaciones · PoC E2

Servicio Spring Boot para RF-01, RF-02 y la consulta de estado de RF-05.
El contrato de trabajo es el borrador de la PR #62 y el sobre del evento es
el borrador de la PR #59. Verificar la versión congelada antes de integrar.

- GET y POST /api/v1/convocatorias.
- POST /api/v1/postulaciones.
- GET /api/v1/postulaciones/{postulacionId}.

La PoC registra ENVIADA y PENDIENTE. El identificador del estudiante viene
de sub y los roles de realm_access.roles. La migración de Flyway crea
la base de Postulaciones. El alta, la auditoría y el ingreso en outbox
se confirman en una sola transacción. El publicador conserva pendientes
los mensajes sin confirmación o sin ruta. Una confirmación seguida de un
fallo al guardar puede causar reenvío con el mismo idEvento; el consumidor
debe deduplicarlo.

## Pruebas

Ejecutar ./mvnw test (Linux) o .\mvnw.cmd test (PowerShell) con Java 21
y Docker activo. Las pruebas usan una base PostgreSQL desechable y JWT
simulados. La prueba de extremo a extremo requiere Gateway, Keycloak y
la cola de Notificaciones.

## Configuración

Exportar BD_POSTULACIONES_URL (URL JDBC), BD_POSTULACIONES_USUARIO,
BD_POSTULACIONES_CLAVE, SGAC_ISSUER_EXTERNO, SGAC_JWKS_INTERNO,
RABBITMQ_HOST, RABBITMQ_USUARIO y RABBITMQ_CLAVE. El puerto interno es
8081 y el chequeo HTTP es GET /actuator/health. El estado de RabbitMQ
no se incluye en la salud del servicio porque Postulaciones puede
recibir solicitudes durante una caída del broker.
