# ADR-003: Descomposición en servicios y base de datos por servicio

> Recoge la decisión de dar base propia a Elegibilidad y Notificaciones, que viene del ADR-005 del taller (repositorio FORM-TL-02, `docs/adr/ADR-005-darwin-base-propia-elegibilidad-y-notificaciones.md`, 28-11-2026). Allí estaba como «Propuesto»; aquí queda aceptada.

## Estado

Aceptado

## Fecha

2026-12-04

## Responsable

SANCHEZ VERA DARWIN JOEL (Arquitecto)

## Contexto

ADR-001 eligió servicios por capacidad de negocio, pero en E1 Elegibilidad y Notificaciones no tenían datos propios y RF-05 figuraba con dos servicios. En E2 cada servicio debe tener su propia base y ningún dato puede leerse en la base de otro. Las condiciones que influyen son:

- **RNF-02.** El pico del último día de inscripción (100 usuarios simultáneos) cae solo sobre la recepción de postulaciones.
- **RNF-03.** La recepción debe seguir disponible aunque fallen la evaluación, el seguimiento o los avisos.
- **RNF-04.** Si el SGA no responde, la postulación queda en «Validación pendiente» y se revalida después.
- **RNF-10.** El SGAC solo lee del SGA; RF-03 exige dejar el resultado de cada requisito con la fecha de consulta y RNF-07 pide conservar la trazabilidad 2 años.
- **RNF-11.** Cada servicio se actualiza sin redesplegar los demás.
- **Avisos.** RabbitMQ entrega «al menos una vez» (ADR-002), así que Notificaciones recibe eventos repetidos y necesita recordar cuáles procesó.
- **Revisión del taller.** Angello observó que RF-05 tenía dos dueños y que así no se puede decir qué servicio cambia cuando cambia el requisito.

## Opciones consideradas

### Opción A: cinco servicios por capacidad, cada uno con su base (la vigente, completada)

Postulaciones, Elegibilidad, Evaluación, Seguimiento y Notificaciones. Elegibilidad y Notificaciones reciben una base propia con lo mínimo que necesitan.

- Ventajas: escala solo Postulaciones en el pico; la falla del SGA queda en Elegibilidad; cada servicio se despliega y respalda por separado; el número de piezas es manejable para tres personas.
- Desventajas: cinco bases que crear, respaldar (RNF-05) y vigilar; los datos de otro servicio llegan por red o por eventos.

### Opción B: grano fino

Un servicio por entidad: convocatorias, documentos, méritos, oposición, ranking, sesiones, informes y certificados.

- Ventajas: máxima independencia de despliegue.
- Desventajas: más de diez contratos y bases para un equipo de tres; casi todos los cambios de un RF tocarían varios servicios. ADR-001 ya descartó esta opción por su costo operativo.

### Opción C: Elegibilidad integrada en Postulaciones

Postulaciones consulta directamente al SGA y se eliminan I-05 y un contenedor.

- Ventajas: una llamada de red y una base menos.
- Desventajas: la dependencia del SGA entra en el servicio que recibe el pico; un SGA lento consumiría hilos de Postulaciones justo cuando debe estar disponible (RNF-03). El punto único de contacto con el SGA (RNF-10) deja de ser visible y el contrato de I-05 de E1 se pierde.

### Sub-decisión: datos de Elegibilidad y Notificaciones

| Alternativa | Por qué se descarta o se elige |
| --- | --- |
| Seguir sin datos | Incumple «una base por servicio»; Elegibilidad no deja evidencia de sus lecturas al SGA y Notificaciones no puede descartar duplicados |
| Elegibilidad guarda una copia del expediente como caché | Validaría con datos viejos, contradice RNF-04 («Validación pendiente» si el SGA no responde) y guarda más datos personales de los necesarios (LOPDP) |
| Elegibilidad guarda solo el registro de consultas; Notificaciones guarda avisos y eventos procesados | **Elegida.** Cumple el requisito, deja evidencia de RF-03, RNF-07 y RNF-10, y hace idempotente el consumo de eventos |

## Decisión tomada

Se adopta la **opción A**. La tabla fija qué posee cada servicio y cómo consulta lo que no es suyo. Ningún servicio tiene credenciales de la base de otro.

| Servicio | Capacidad | RF de los que es dueño | Datos propios | Datos de otros servicios |
| --- | --- | --- | --- | --- |
| Postulaciones | Convocatoria y postulación | RF-01, RF-02, RF-04, RF-05a | `bd-postulaciones`: convocatorias, postulaciones, documentos, historial de estados y outbox | Resultado académico por REST a Elegibilidad (I-05). Publica `postulacion.estado-cambiado` (I-08) |
| Elegibilidad | Verificación académica | RF-03 | `bd-elegibilidad`: cada consulta al SGA con su fecha, código de respuesta y resultado por requisito; nunca el expediente | Lee el SGA por REST, solo lectura (I-06) |
| Evaluación | Méritos, oposición y resultados | RF-06, RF-07, RF-08 | `bd-evaluacion`: rúbricas, puntajes con versión, sorteos, orden de mérito y outbox | Postulaciones validadas por REST (I-07). Publica citaciones y resultados (I-09) |
| Seguimiento | Ejecución y cierre de la ayudantía | RF-09, RF-10, RF-11, RF-12 | `bd-seguimiento`: ayudantías, planificaciones, sesiones, informes, certificados y outbox | Recibe los resultados publicados por evento (I-12). Publica el informe revisado (I-10) |
| Notificaciones | Avisos al usuario | RF-05b | `bd-notificaciones`: avisos, destinatario, estado de entrega, intentos y eventos procesados | Solo por eventos de la cola `notificaciones.avisos` (I-11) |

**RF-05.** Se conserva el número para no renumerar los 12 RF de E1, pero se divide en dos partes con un dueño cada una: **RF-05a**, consultar el estado de la postulación (Postulaciones, que es dueño del estado), y **RF-05b**, recibir avisos de los cambios de estado (Notificaciones). Si cambia la forma de consultar, cambia Postulaciones; si cambia el aviso, cambia Notificaciones. Los avisos que derivan de RF-08 y RF-11 los entrega Notificaciones, pero esos RF pertenecen al servicio que registra el cambio.

**Plataforma.** El API Gateway y Keycloak no tienen RF. Se justifican con RNF-06 (autenticación en todas las operaciones protegidas), RNF-08 (TLS en un solo punto de entrada), RNF-02 y RNF-03 (cuota de solicitudes) y RNF-11 (los clientes no conocen la topología interna). Keycloak tiene su propia base, `bd-identidad` (ADR-006).

**Elegibilidad.** No se usa como caché: cada validación vuelve a consultar el SGA. El registro de consultas se conserva 2 años desde el cierre de la convocatoria (RNF-07) y luego se elimina. El contrato de I-05 (1.0.0) no cambia.

**Alcance de E2.** La PoC implementa Postulaciones y Notificaciones con sus bases. Elegibilidad, Evaluación y Seguimiento quedan diseñados y se implementan en la Semana 7.

## Consecuencias

- Positivas:
  - Cada RF tiene un único servicio dueño, y cada servicio tiene al menos un RF.
  - Postulaciones se escala sola en el pico y sigue recibiendo aunque fallen el SGA, Evaluación, Seguimiento o Notificaciones.
  - Las lecturas al SGA quedan auditadas y los avisos repetidos no llegan dos veces al usuario.
  - Las redes de datos de Compose (una por base) impiden que un servicio alcance una base ajena.
- Negativas:
  - Cinco bases de servicios y una de identidad que respaldar y restaurar dentro de los tiempos de RNF-05.
  - Los datos que cruzan servicios son consistentes en forma eventual cuando viajan por eventos; por eso los datos que deciden quién gana una ayudantía se piden por REST en el momento (sección CAP).
  - Hay que programar la eliminación del registro de consultas de Elegibilidad cuando vence el plazo.
  - La matriz de trazabilidad pasa a 13 filas porque RF-05 se divide en dos partes.

## Requisitos relacionados

RF-01 a RF-12; RNF-02, RNF-03, RNF-04, RNF-05, RNF-06, RNF-07, RNF-08, RNF-10, RNF-11.

## Referencias

1. ADR-001, estilo de arquitectura: `docs/adr/ADR-001-estilo-de-arquitectura.md`.
2. ADR-002, mecanismo de comunicación: `docs/adr/ADR-002-mecanismo-de-comunicacion.md`.
3. ADR-005 del taller (origen de la base propia): https://github.com/jcedenoi4/FORM-TL-02/blob/main/docs/adr/ADR-005-darwin-base-propia-elegibilidad-y-notificaciones.md
4. Revisión cruzada de Angello Mendoza, 29-11-2026: https://github.com/jcedenoi4/FORM-TL-02/blob/main/docs/evidencias/angello/revision-angello-darwin-2026-11-29.md
5. Acuerdo técnico de E2: `docs/acuerdos/acuerdo-tecnico-e2.md`.
