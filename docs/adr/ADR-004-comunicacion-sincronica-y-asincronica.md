# ADR-004: Comunicación sincrónica y asincrónica

## Estado

En revisión del equipo.

## Fecha

2026-12-06

## Responsable

QUINTERO RICO LUIS DAVID (Responsable de documentación).

## Contexto

El SGAC combina operaciones que necesitan una respuesta inmediata con procesos derivados que pueden completarse después. Las consultas y registros de convocatorias, postulaciones y validación académica requieren una respuesta HTTP para que el cliente conozca el resultado de su solicitud. En cambio, el envío de avisos no debe bloquear la recepción de postulaciones ni depender de que Notificaciones esté disponible en ese instante.

La decisión debe respetar la separación de datos por servicio (ADR-003), las interacciones I-01 a I-13 del modelo de arquitectura y los requisitos de disponibilidad y trazabilidad. También debe evitar que una ruta interna de servicio a servicio se publique como operación de usuario a través del API Gateway.

## Opciones consideradas

### Opción A: REST para todas las interacciones

Cada servicio invoca directamente al servicio destino mediante HTTP.

- Ventajas: flujo sencillo de solicitar y responder; contratos explícitos; fácil inspección con herramientas HTTP.
- Desventajas: el productor queda acoplado a la disponibilidad del consumidor; una caída de Notificaciones podría afectar el flujo que origina el aviso si la llamada se ejecuta dentro de la solicitud del usuario.

### Opción B: mensajería para todas las interacciones

Las consultas, registros y avisos se intercambian mediante RabbitMQ.

- Ventajas: desacoplamiento temporal y persistencia de mensajes.
- Desventajas: las operaciones que necesitan una respuesta inmediata requieren implementar correlación, espera y manejo de tiempos agotados sobre la cola; aumenta la complejidad sin aportar valor a las consultas del usuario.

### Opción C: REST sincrónico y RabbitMQ asincrónico (elegida)

Se utiliza REST sobre HTTP/JSON para las interacciones que necesitan respuesta inmediata y RabbitMQ para propagar hechos de negocio que otros servicios procesan posteriormente.

## Decisión

1. **REST sincrónico:** se utiliza en las interacciones I-02 a I-07. Incluye las operaciones iniciadas por el cliente y las llamadas internas entre servicios. I-05 (Postulaciones → Elegibilidad) e I-07 (Evaluación → Postulaciones) son comunicaciones internas: no se publican como rutas de uso directo del cliente ni se exponen como operaciones públicas del Gateway.
2. **RabbitMQ asincrónico:** se utiliza en las interacciones I-08 a I-13 para propagar cambios y resultados que originan notificaciones o actualizaciones en otros servicios. El intercambio y las colas se declaran durables y los mensajes se publican de forma persistente.
3. **Consistencia de publicación:** Postulaciones registra el cambio de estado y el evento en su outbox dentro de la misma transacción. El publicador transmite el evento pendiente y registra la confirmación de publicación. Así, la indisponibilidad temporal del broker no revierte la postulación aceptada.
4. **Consumo idempotente:** Notificaciones registra el identificador del evento procesado y el aviso en una misma transacción. Si recibe de nuevo el mismo identificador, no crea un segundo aviso. El consumidor confirma el mensaje después de persistir el resultado.
5. **Fallos y reintentos:** las llamadas REST respetan los tiempos de espera y las respuestas de error acordadas para cada interacción. En mensajería, los fallos transitorios tienen reintentos limitados y los mensajes que agotan la política se derivan a la cola de descartes (DLQ); los mensajes inválidos no deben entrar en un ciclo infinito de reencolado.

## Consecuencias

- La recepción de postulaciones no necesita esperar a que Notificaciones procese el aviso.
- REST conserva un contrato verificable para las operaciones que requieren respuesta inmediata.
- RabbitMQ permite que el consumidor procese eventos cuando vuelva a estar disponible, pero introduce la necesidad de operar el broker, supervisar colas y atender mensajes en DLQ.
- La entrega de mensajes es al menos una vez; por ello, la idempotencia del consumidor es obligatoria y no debe confundirse con una garantía de entrega exactamente una vez.
- Las rutas internas I-05 e I-07 deben documentarse como interfaces entre servicios, con autenticación y autorización de servicio, sin presentarlas como endpoints públicos para el usuario.
- La forma definitiva de los payloads, los parámetros de reintento y la conformidad de cada operación deben mantenerse alineados con `api/openapi.yaml`, el esquema de eventos y el acuerdo técnico E2. Cualquier cambio posterior requiere revisión de los responsables de los servicios afectados.

## Verificación y límites

La documentación de E2 registra el uso de REST para las operaciones de la PoC y el patrón outbox para la publicación de eventos. Las pruebas de la infraestructura y del consumidor deben distinguirse de la validación estática de los contratos. La aceptación de este ADR queda pendiente de revisión de Darwin y Melanie, especialmente en lo relativo a las interacciones internas, la seguridad entre servicios y la política concreta de reintentos.

## Referencias internas

- ADR-002: mecanismo de comunicación principal.
- ADR-003: descomposición en servicios y base de datos por servicio.
- `docs/acuerdos/acuerdo-tecnico-e2.md`.
- `api/openapi.yaml`.
- `api/eventos/postulacion-estado-cambiado-v1.schema.json`.
