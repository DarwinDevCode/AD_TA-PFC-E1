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

La identidad procede del claim sub y los roles de realm_access.roles. El acuerdo técnico del 4 de diciembre fija el emisor `http://localhost:8080/auth/realms/sgac` y el token en `http://localhost:8080/auth/realms/sgac/protocol/openid-connect/token`. El cliente `sgac-pruebas` utiliza la concesión directa únicamente en la PoC local. I-05 e I-07 son internas, sin exposición por el gateway; las credenciales de cliente corresponden al diseño de Semana 7. Las rutas de semana 7 no deben anunciarse como implementadas.

El PR #62 contiene la versión 0.2.0 con 19 operaciones. Para validar desde la raíz de una copia que incluya dicho PR y `src/contrato/elegibilidad-v1.yaml`, ejecutar en PowerShell:

```powershell
py -m pip install openapi-spec-validator
whoami
hostname
Get-Date
py -m openapi_spec_validator api/openapi.yaml
```

Revisar también en Swagger Editor, conservando o resolviendo las referencias externas de I-05. Al agregar una operación, definir operationId único, parámetros, seguridad, roles, ejemplos, respuestas y referencias a los componentes comunes. La paginación empieza en 0, con tamaño por defecto 20 y máximo 100. Los errores usan application/problem+json (RFC 9457). Comparar posteriormente los ejemplos y códigos con las respuestas reales de la PoC.

## Evento de Postulaciones

El esquema [postulacion-estado-cambiado-v1.schema.json](eventos/postulacion-estado-cambiado-v1.schema.json) describe el alta de la PoC: estadoAnterior nulo, estadoNuevo ENVIADA y validacion PENDIENTE. No define todavía transiciones posteriores.

| Elemento | Valor acordado |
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

El productor registra el evento en el outbox junto con la postulación. El consumidor debe persistir el aviso y el identificador del evento de forma atómica antes de confirmar el mensaje. Si el mismo idEvento vuelve a llegar, no debe crear otro aviso. Los mensajes inválidos deben rechazarse sin reencolado infinito. Los fallos transitorios requieren reintentos limitados; comprobar la configuración efectiva del consumidor antes de afirmar su comportamiento.

### Validación reproducible

En PowerShell, desde la raíz:

```powershell
py -m pip install jsonschema
py -c "import json; from jsonschema import Draft202012Validator, FormatChecker; s=json.load(open('api/eventos/postulacion-estado-cambiado-v1.schema.json', encoding='utf-8')); Draft202012Validator.check_schema(s); v=Draft202012Validator(s, format_checker=FormatChecker()); [v.validate(e) for e in s['examples']]; print('Ejemplos válidos')"
```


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

## Reproducción en CachyOS (Bash)

Desde un clon limpio de main, recuperar únicamente el contrato del PR #62:

```bash
git fetch origin
git restore --source=origin/feat/E2-61-openapi-poc -- api/openapi.yaml
git rev-parse origin/feat/E2-61-openapi-poc
python -m venv ~/.venvs/sgac
source ~/.venvs/sgac/bin/activate
pip install openapi-spec-validator jsonschema
whoami
hostname
date -Iseconds
python -m openapi_spec_validator api/openapi.yaml
```

El 6 de diciembre, Luis mostró en su terminal CachyOS el resultado
`api/openapi.yaml: OK` a las 15:41 (UTC-05). La captura original queda
pendiente de incorporación por su autor; la revisión M-12 sigue pendiente.
La validación sintáctica no demuestra conformidad de la implementación.

Para repetir la aceptación de main, completar .env a partir de .env.example
con credenciales locales, iniciar Docker y ejecutar:

```bash
sudo docker compose -f docker-compose.yml -f compose.poc.yml config --quiet
sudo docker compose -f docker-compose.yml -f compose.poc.yml up --build -d --wait --wait-timeout 300
sudo docker compose -f docker-compose.yml -f compose.poc.yml ps
```

Con los tokens efímeros SGAC_TOKEN_COORDINADOR y SGAC_TOKEN_ESTUDIANTE
exportados en Bash, ejecutar `bash scripts/verificar-poc.sh`. No mostrar
tokens ni .env en las capturas. El script comprueba la coincidencia entre
la referencia del aviso y el identificador de la postulación. No se
declara una nueva corrida de Docker en esta actualización documental.

## Resultado observado de la PoC (6 de diciembre de 2026)

En la sesión de CachyOS de Luis se observaron ocho contenedores saludables,
autenticación de coordinador y estudiante, y finalización satisfactoria de
`scripts/verificar-poc.sh` con los códigos 401, 200, 201, 404, 409 y 422.
La consulta posterior al gateway devolvió un aviso de tipo
`postulacion.estado-cambiado`, título «Postulación recibida» y estado
`ENVIADO_SIMULADO`, con referencia a la postulación comprobada.

Capturas originales pendientes de incorporación por Luis: contenedores,
resultado limpio del script y consulta de notificaciones (e2-05).
No publicar capturas que expongan credenciales o tokens. Estos resultados
corresponden a la sesión observada, no a una ejecución independiente de
este asistente ni a una validación de todas las operaciones de Semana 7.
La prueba de recepción tampoco sustituye una prueba específica de
duplicados, DLQ o aislamiento entre usuarios.

## Coordinación pendiente

- Darwin: acuerdo técnico registrado en `docs/acuerdos/acuerdo-tecnico-e2.md`; revisar las propuestas de Semana 7.
- Melanie: comprobar conformidad del contrato con la PoC (M-12) y revisar los PR #59, #62 y #69. La topología ya está fijada en el acuerdo.
- Notificaciones: recepción y consulta autenticada observadas; comprobar por separado duplicados, rechazo y aislamiento en la versión final.
- No congelar el contrato ni cerrar el issue hasta completar la revisión humana.
