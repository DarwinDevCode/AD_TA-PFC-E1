# Registro de decisiones de arquitectura

Un ADR (registro de decisión de arquitectura) documenta una decisión que afecta al diseño del proyecto. Registra el contexto, las opciones consideradas, la decisión tomada y sus consecuencias.

Usa la convención de nombres `ADR-NNN-titulo-en-minusculas-con-guiones.md`, con un número de tres dígitos.

| ADR | Decisión | Responsable | Estado |
| --- | --- | --- | --- |
| [ADR-001](ADR-001-estilo-de-arquitectura.md) | Estilo de arquitectura | Darwin | Aceptado |
| [ADR-002](ADR-002-mecanismo-de-comunicacion.md) | Mecanismo de comunicación principal | Darwin | Aceptado; su punto 3 lo modifica ADR-007 |
| [ADR-003](ADR-003-descomposicion-en-servicios.md) | Descomposición en servicios y base de datos por servicio | Darwin | Aceptado |
| [ADR-004](ADR-004-comunicacion-sincronica-y-asincronica.md) | Comunicación sincrónica y asincrónica | Luis | En elaboración |
| [ADR-005](ADR-005-estrategia-de-contenerizacion.md) | Estrategia de contenerización | Melanie | Propuesto |
| [ADR-006](ADR-006-api-gateway-e-identidad.md) | API Gateway, cliente móvil y emisión del JWT | Darwin | Aceptado |
| [ADR-007](ADR-007-cambio-de-stack.md) | Cambio de stack a Spring Boot, Angular y PostgreSQL por servicio | Darwin | Aceptado |

## Origen de ADR-003, ADR-006 y ADR-007

Estos tres ADR vienen del taller FORM-TL-02 (https://github.com/jcedenoi4/FORM-TL-02, 28-11-2026), donde tenían otra numeración. Se renumeraron según el enunciado de E2:

| Número en el taller | Archivo en el taller | Número en el PFC |
| --- | --- | --- |
| ADR-003 | `ADR-003-darwin-api-gateway-y-cliente-movil.md` | ADR-006 |
| ADR-004 | `ADR-004-darwin-cambio-de-stack.md` | ADR-007 |
| ADR-005 | `ADR-005-darwin-base-propia-elegibilidad-y-notificaciones.md` | Integrado en ADR-003 |

Cuando un documento del taller cita el «ADR-003» o el «ADR-004» del SGAC, se refiere a ADR-006 y ADR-007 de este repositorio.
