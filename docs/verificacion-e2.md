# Verificación local de E2

Este borrador integra las fuentes disponibles de Gateway, Keycloak,
Postulaciones, infraestructura, OpenAPI, eventos y documentación. Usa
datos sintéticos y credenciales de prueba efímeras.

## Cómo repetir la prueba de Postulaciones y outbox

Desde esta copia local, con Docker Desktop iniciado y jsonschema
disponible en Python, ejecutar:

    py -X utf8 scripts/verificar-outbox-local.py

La prueba selecciona un puerto local, genera credenciales y crea un
proyecto Compose exclusivo. Al terminar detiene sus contenedores y
elimina únicamente los volúmenes de ese proyecto desechable.
La cola qa.outbox es un receptor de prueba, separado del servicio
Notificaciones. No registra avisos para usuarios ni verifica la
deduplicación del consumidor.

La primera corrida permitió guardar una postulación con RabbitMQ
detenido y observó el reintento. Al recrear RabbitMQ, el contenedor
cambió el nombre del nodo y la cola duradera dejó de estar disponible,
aunque Compose conservó el volumen. Se fijó el hostname en Compose para
mantener el nombre del nodo en las recreaciones. Los despliegues previos
con un nombre de nodo distinto requieren revisar su volumen antes de
aplicar el cambio. No usar los comandos de limpieza de QA para esos datos.

## Resultado confirmado tras fijar el nombre del nodo

- Siete contenedores saludables. Gateway fue el único puerto publicado.
- Keycloak emitió los tokens de prueba. Gateway devolvió 401 sin token,
  Postulaciones 403 para el rol incorrecto y 422 para la convocatoria cerrada.
- Con RabbitMQ detenido se obtuvo 201 al postular y 200 al recuperar la
  misma postulación. El duplicado devolvió 409. El evento quedó pendiente
  y el outbox incrementó la cuenta de intentos.
- Tras recrear RabbitMQ, la cola de prueba recibió el mismo evento con
  entrega persistente. Su payload validó contra JSON Schema Draft 2020-12,
  el message_id coincidió con el identificador del evento y el outbox
  guardó la confirmación de publicación.
- La ruta de avisos devolvió 503 mientras faltaba Notificaciones.
  El ensayo no prueba la entrega ni deduplicación del aviso del estudiante.

## Reejecución del esqueleto de E1

El script src/pruebas/prueba-comunicacion.py pasó con los tres procesos
de E1. El SGA simulado detenido produjo 503 en Elegibilidad, Postulaciones
conservó el registro pendiente y revalidó ese mismo identificador sin
duplicados 52,6 s después de recuperar el simulador. El registro del SGA
mostró siete lecturas y cero escrituras.

## Evidencia documental

- Se verificaron formalmente el OpenAPI 3.0.3 y el esquema del evento.
  La versión congelada y la conformidad contra los contratos definitivos siguen pendientes.
- Se actualizaron los costos de la distribución, los escenarios CAP/PACELC,
  los objetivos y las fuentes de sus indicadores. RF-05a corresponde a
  Postulaciones y RF-05b a Notificaciones.
- Las metas de carga siguen siendo hipótesis de diseño. Las cifras de la
  UNAE pertenecen a otra convocatoria y el acta no cuantifica la demanda
  de la UTEQ. Mantener esta distinción hasta obtener registros locales.

## Trazabilidad del levantamiento

| Evidencia | RNF | Qué queda por validar |
| --- | --- | --- |
| [Acta, P10, P12 y P13](../evidencias/levantamiento/acta-entrevista-2026-11-21.md) | RNF-01 y RNF-02 | Obtener conteos por convocatoria y concurrencia real en períodos de alta actividad. Después ejecutar la prueba de carga prevista para E4. |
| Acta, P14 | RNF-03 | Confirmar la ventana de inscripción con Coordinación y medir disponibilidad sobre el entorno de despliegue. |
| Acta, P15 a P17 | RNF-04 y RNF-10 | El procedimiento institucional de contingencia con el SGA está por precisar. El ensayo del outbox en E2 cubre una falla de RabbitMQ, distinta de la caída del SGA ensayada en E1. |
| Acta, P21 | RNF-05 | Confirmar la política de respaldos con el responsable del dato y medir la recuperación real por servicio. |

El control local de archivos de texto comprobó cinco patrones de
credenciales y claves, sin coincidencias. El archivo .env sigue ignorado.
Esto no sustituye la revisión del historial del commit de entrega.

## Integración del 5 de diciembre

Se incorporó Notificaciones de la PR #69 a la configuración de Compose.
Se añadió una regla LF para su Maven Wrapper en la rama de integración.
Con CRLF, la construcción Linux falló antes de arrancar la aplicación.

Los resultados del ensayo de Darwin con ocho contenedores, entrega de
avisos, deduplicación, cola de descartes y respuesta 503 están en
[gateway/README.md](../gateway/README.md). Las secciones 19 y 22 incorporan esos resultados.

## Cierre pendiente

- Cotejar la PoC con los contratos definitivos.
- Registrar el video personal. Darwin incorporó su bosquejo H0 en evidencias/sesiones-diseno/.
- Compilar y revisar el historial de secretos del commit final de entrega. Confirmar el commit oficial de E1 antes
  de etiquetarlo.

## Corrida local de aceptación

La segunda corrida local levantó ocho contenedores saludables con el wrapper de Notificaciones en LF. El script de aceptación pasó con 401, 200, 201, 404, 409 y 422 y recuperó el aviso vinculado a la postulación. El script envía JSON por la entrada estándar de curl para funcionar en Git Bash.

## Verificación desde main, 6 de diciembre de 2026

La prueba partió de un clon limpio de main en 801566b, después de integrar
#79, #66, #69, #64 y #65. El Maven Wrapper de Notificaciones se descargó
con LF y las cuatro pruebas unitarias pasaron en Linux.

- Ocho contenedores saludables. Solo Gateway publicó un puerto en el host.
- La aceptación obtuvo los estados 401, 200, 201, 404, 409 y 422, y recuperó
  el aviso correspondiente al identificador de la postulación.
- Al recrear RabbitMQ con Notificaciones detenido y conservar su volumen,
  siguieron presentes las colas duraderas de avisos y descartes.

### Capturas de la PoC

La [PR #80](https://github.com/DarwinDevCode/AD_TA-PFC-E1/pull/80) incorporó
las dos capturas del [issue #50](https://github.com/DarwinDevCode/AD_TA-PFC-E1/issues/50),
cerrado como completado.

- [Estado de Compose](../evidencias/capturas/e2-01-contenedores.png): ocho servicios saludables.
- [Postulación y aviso](../evidencias/capturas/e2-02-postulacion-aviso.png): alta HTTP 201
  y consulta HTTP 200 con el aviso ENVIADO_SIMULADO y la misma referencia.

## Repetir la aceptación

Desde Bash, ejecutar scripts/verificar-poc.sh con curl y jq contra la PoC.
Usar SGAC_TOKEN_COORDINADOR y SGAC_TOKEN_ESTUDIANTE con tokens efímeros.
SGAC_URL apunta a Gateway y por defecto es http://127.0.0.1:8080.
El script crea datos sintéticos y comprueba que el aviso corresponda a la
misma postulación. Mantener los tokens fuera del historial y las capturas.
