# Contratos del SGAC — E2

**Estado:** borrador provisional para revisión del equipo. Preparado con asistencia de IA; no constituye evidencia de ejecución.

## API REST

El contrato `openapi.yaml` se desarrolla en el PR #62. Las cinco operaciones de la PoC son:

| Método | Ruta | Acceso |
| --- | --- | --- |
| GET | /api/v1/convocatorias | Usuario autenticado |
| POST | /api/v1/convocatorias | Coordinador |
| POST | /api/v1/postulaciones | Estudiante |
| GET | /api/v1/postulaciones/{postulacionId} | Titular o coordinador |
| GET | /api/v1/notificaciones | Usuario autenticado, solo avisos propios |

La identidad procede del claim sub y los roles de realm_access.roles. El emisor y la URL de token están pendientes de Darwin. Las rutas de semana 7 no deben anunciarse como implementadas.

Para revisar el contrato, abrir el archivo en Swagger Editor y comprobar que no haya errores. Al agregar una operación, definir operationId único, parámetros, seguridad, roles, ejemplos, respuestas y referencias a los componentes comunes. La paginación empieza en 0, con tamaño por defecto 20 y máximo 100. Los errores usan application/problem+json (RFC 9457). Comparar posteriormente los ejemplos y códigos con las respuestas reales de la PoC.

## Evento de Postulaciones

El esquema [postulacion-estado-cambiado-v1.schema.json](eventos/postulacion-estado-cambiado-v1.schema.json) describe el alta de la PoC: estadoAnterior nulo, estadoNuevo ENVIADA y validacion PENDIENTE. No define todavía transiciones posteriores.

| Elemento | Valor provisional |
| --- | --- |
| Productor | postulaciones |
| Exchange | sgac.eventos (topic, durable) |
| Routing key | postulacion.estado-cambiado |
| Cola | notificaciones.avisos (durable) |
| Exchange de rechazo | sgac.eventos.dlx |
| Cola de rechazo | notificaciones.avisos.dlq |
| content_type | application/json |
| message_id | idEvento |
| Entrega | Persistente, al menos una vez |

El productor registra el evento en el outbox junto con la postulación. El consumidor debe persistir el aviso y el identificador del evento de forma atómica antes de confirmar el mensaje. Si el mismo idEvento vuelve a llegar, no debe crear otro aviso. Los mensajes inválidos deben rechazarse sin reencolado infinito. Los fallos transitorios requieren reintentos limitados; sus valores se acuerdan con Melanie.

### Validación reproducible

Desde la raíz de la rama que contiene el esquema, con Python y el paquete jsonschema instalado:

```bash
python - <<'PY'
import json
from pathlib import Path
from jsonschema import Draft202012Validator, FormatChecker

schema = json.loads(Path("api/eventos/postulacion-estado-cambiado-v1.schema.json").read_text())
Draft202012Validator.check_schema(schema)
validator = Draft202012Validator(schema, format_checker=FormatChecker())
for example in schema["examples"]:
    validator.validate(example)
print("Ejemplos válidos")
PY
```

Este comando es una instrucción para reproducir la validación, no una captura ni un resultado de ejecución. Para la integración, validar también el cuerpo de un mensaje real del productor y comprobar que message_id coincide con idEvento.

## Coordinación pendiente

- Darwin: confirmar H0, emisor, versiones y ubicación de las operaciones internas.
- Melanie: revisar el esquema frente al productor del PR #66 y confirmar topología y reintentos.
- Notificaciones: comprobar recepción, duplicados, rechazo y consulta autenticada cuando los servicios estén disponibles.
- No congelar el contrato ni cerrar el issue hasta completar la revisión humana.
