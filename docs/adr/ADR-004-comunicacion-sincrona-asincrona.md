# ADR-004: Comunicación síncrona y asíncrona de E2

## Estado

Propuesto para revisión del equipo. Desarrolla ADR-002 y el acuerdo técnico E2 del 4 de diciembre de 2026; no modifica las interfaces acordadas.

## Contexto

El estudiante necesita una respuesta inmediata al registrar una postulación (RF-02) y consultar su estado (RF-05a). El aviso posterior (RF-05b) no debe impedir el registro si el consumidor o el intermediario está indisponible. Evaluación y Seguimiento tendrán necesidades equivalentes en RF-08 y RF-11.

## Alternativas y decisión

REST/HTTP con JSON se mantiene para consultas y registros síncronos I-02 a I-07: es interoperable con el navegador, permite contratos OpenAPI y códigos HTTP verificables. gRPC ofrece contratos binarios y generación de clientes, pero añade adaptación para el navegador y herramientas adicionales. PE-U1 no comparó REST con gRPC; no se afirma superioridad de latencia.

Para I-08 a I-13 se mantiene RabbitMQ frente a Kafka por tres razones:

1. Los avisos son tareas dirigidas a consumidores mediante claves de enrutamiento, confirmación y rechazo; una cola durable y una DLQ encajan directamente con este flujo.
2. E2 no exige conservar un historial de eventos para reproducción masiva ni procesamiento de flujos por particiones. El historial de negocio permanece en la base del productor.
3. Para la PoC local, operar el broker y sus colas ya acordados reduce el trabajo de configuración y pruebas respecto a introducir una plataforma de log distribuido. No implica que Kafka sea incapaz de resolver estos casos ni constituye una comparación medida de rendimiento.

## Contrato y garantías

El productor registra el evento junto con la postulación en la misma transacción (outbox). Publica de forma persistente en el exchange topic durable sgac.eventos, con routing key postulacion.estado-cambiado y message_id igual a idEvento. Solo marca la publicación tras confirmación del broker.

Notificaciones consume notificaciones.avisos y registra el aviso de forma idempotente por idEvento en su propia base. Una entrega repetida no crea otro aviso. La garantía es al menos una vez, no exactamente una vez en el transporte. El consumidor confirma después del procesamiento; la configuración actual limita los intentos a tres y rechaza sin reencolar indefinidamente, hacia sgac.eventos.dlx y notificaciones.avisos.dlq.

Si el broker falla, el outbox conserva el evento pendiente. Si el consumidor está detenido, los mensajes ya encolados esperan en la cola durable mientras se conserva el almacenamiento del broker. No se garantiza recuperación ante pérdida del volumen. El envío de correo es simulado. La consulta de avisos exige JWT y filtra por sub.

## Consecuencias y verificación

Se desacopla la disponibilidad del consumidor del registro de postulaciones, a cambio de consistencia eventual, almacenamiento adicional, supervisión del outbox y la DLQ, y tratamiento de duplicados. No se promete orden global de eventos. Se debe probar alta con broker detenido, recuperación, entrega duplicada, rechazo de mensaje inválido y aislamiento de avisos entre usuarios.

Los resultados registrados por el equipo en la rama de integración no sustituyen una corrida del commit final. La capacidad y latencia se medirán en PE-U2.

## Referencias internas

- ADR-002, mecanismo de comunicación principal.
- docs/acuerdos/acuerdo-tecnico-e2.md, apartados 4 a 8 y 11.
- api/eventos/postulacion-estado-cambiado-v1.schema.json.
- PR #59, #62, #66 y #69.

Borrador preparado con asistencia de ChatGPT; requiere revisión humana.
