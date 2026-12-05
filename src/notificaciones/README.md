# Notificaciones · borrador E2
Servicio Java 21 / Spring Boot 3.5.9, puerto interno 8085. Consume postulacion.estado-cambiado v1, persiste en PostgreSQL y devuelve los avisos del sub del JWT, paginados. No envía correos reales. El consumidor inserta el idEvento y el aviso dentro de una sola transacción; ON CONFLICT evita duplicados incluso con entregas concurrentes. El ACK se produce al terminar el listener. Si falla, se reintenta hasta tres intentos (esperas de 1 y 2 s) y se rechaza sin reencolar hacia la DLQ.

## Ficha para Compose (Melanie)
- build: ./src/notificaciones
- redes: servicios, datos-notificaciones; no publicar puerto al host.
- dependencias saludables: bd-notificaciones, rabbitmq, keycloak.
- BD_NOTIFICACIONES_URL: jdbc:postgresql://bd-notificaciones:5432/notificaciones
- Variables obligatorias: BD_NOTIFICACIONES_USUARIO, BD_NOTIFICACIONES_CLAVE, RABBITMQ_USUARIO, RABBITMQ_CLAVE, SGAC_ISSUER_EXTERNO, SGAC_JWKS_INTERNO. RABBITMQ_HOST: rabbitmq.
- Salud: curl -fsS http://127.0.0.1:8085/actuator/health.
- Exchange topic durable sgac.eventos, cola notificaciones.avisos, routing key postulacion.estado-cambiado. DLX topic sgac.eventos.dlx y cola notificaciones.avisos.dlq; routing key de descarte notificaciones.avisos.dlq (detalle de implementación a revisar con Melanie).
- GET /api/v1/notificaciones?page=0&size=20 por gateway con Authorization Bearer.

## Verificación pendiente
Ejecutar ./mvnw test (Windows: mvnw.cmd test), construir imagen e integrar Compose. Repetir un evento con el mismo id y comprobar un solo aviso, consultar con dos usuarios distintos, probar sin JWT (401), detener el consumidor y comprobar recuperación, publicar un mensaje inválido y comprobar DLQ. No se ha ejecutado Maven ni Docker en la sesión de preparación. Los ejemplos de prueba son sintéticos. Código de borrador preparado con asistencia de ChatGPT; requiere revisión y pruebas de Luis y el equipo.
