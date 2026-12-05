# ADR-006: API Gateway, cliente móvil y emisión del JWT

> **Origen.** Repositorio FORM-TL-02, `docs/adr/ADR-003-darwin-api-gateway-y-cliente-movil.md`, 28-11-2026, donde era el ADR-003 del SGAC. Se trae con la numeración del enunciado de E2: el ADR-004 del taller es ahora ADR-007 y el ADR-005 del taller quedó dentro de ADR-003. Esta versión añade las respuestas a las observaciones 1 y 4 de la revisión de Angello Mendoza (29-11-2026), la decisión sobre los tokens entre servicios y los valores con los que se implementó la PoC.

## Estado

Aceptado

## Fecha

2026-11-28 (taller); actualizado el 2026-12-04

## Responsable

SANCHEZ VERA DARWIN JOEL (Arquitecto)

## Contexto

En E1, la aplicación web llama directamente a Postulaciones, Evaluación y Seguimiento (I-02 a I-04). No hay API Gateway, cliente móvil ni emisor de credenciales. El diseño de E2 exige que el gateway sea la única entrada y que se encargue del enrutamiento, la autenticación y la limitación de solicitudes.

Restricciones que influyen:

- RNF-06: autenticación en el 100 % de las operaciones protegidas, con 0 accesos indebidos en la matriz de los 6 roles.
- RNF-08: TLS en las conexiones que transportan datos del SGAC.
- RNF-02 y RNF-03: pico de inscripción con 100 usuarios simultáneos y recepción disponible el 99 % del tiempo durante los 5 días.
- RNF-11: un servicio se actualiza sin redesplegar los demás.
- RNF-12: 0 dependencias obligatorias de licencia pagada.
- PFC: despliegue en la infraestructura de la UTEQ, cumplimiento de la LOPDP y equipo pequeño.

## Opciones consideradas

### Opción A: sin gateway (como en E1)

- Ventajas: un salto de red menos y ningún contenedor adicional.
- Desventajas: cada servicio implementa la autenticación, el CORS y la limitación por su cuenta. Los clientes conocen la dirección de cada servicio (contra RNF-11).

### Opción B: Spring Cloud Gateway como gateway único para web y móvil

- Ventajas: usa el mismo stack que los servicios (ADR-007). Enrutamiento declarativo, validación del JWT con Spring Security Resource Server y disyuntores con Resilience4j. Licencia Apache 2.0.
- Desventajas: es un punto único de entrada que debe vigilarse y reiniciarse si falla, y agrega un salto de red cuya latencia debe medirse frente a RNF-01.

### Opción C: gateway de terceros (Kong OSS o NGINX)

- Ventajas: productos maduros con alto rendimiento.
- Desventajas: otra tecnología y otro lenguaje de configuración que aprender. Algunas funciones de Kong solo existen en la edición de pago.

### Opción D: un BFF (backend for frontend) por cliente

- Ventajas: cada cliente recibe respuestas a su medida.
- Desventajas: duplica contratos y despliegues. El móvil usa un subconjunto de las mismas operaciones.

### Cliente móvil: Ionic + Angular + Capacitor, Flutter o solo PWA

- Ionic con Capacitor (MIT) reutiliza Angular, los modelos y los servicios HTTP del cliente web, y da acceso a la cámara para las evidencias de RF-09.
- Flutter (BSD) obliga a aprender Dart y a mantener dos bases de código de interfaz.
- Una PWA sola no se instala igual en todos los dispositivos ni accede de forma uniforme a la cámara.

### Emisión del JWT: Keycloak o servicio propio

- Keycloak (Apache 2.0, OpenID Connect) administra usuarios, credenciales y los 6 roles desde su consola, y se despliega en la UTEQ, así que los datos personales no salen de la institución (LOPDP).
- Un servicio propio con Spring Authorization Server sería un microservicio sin RF que hay que programar y asegurar.

### Cuota de solicitudes con varias instancias (observación 1 de Angello)

| Alternativa | Valoración |
| --- | --- |
| Cuota en memoria con una sola instancia del gateway | **Elegida.** Sin componentes nuevos; exacta mientras haya una instancia |
| Cuota en Redis con el `RequestRateLimiter` estándar | Correcta con varias instancias, pero agrega un contenedor que desplegar, respaldar y vigilar sin que la carga lo pida todavía |
| Cuota en memoria con varias instancias | Descartada: cada instancia lleva su cuenta y el límite real se multiplica justo en el pico |

### Llamadas entre servicios (I-05 e I-07)

| Alternativa | Valoración |
| --- | --- |
| Solo la red interna de contenedores | Insuficiente: cualquier contenedor de la red `servicios` podría llamar a Elegibilidad sin identificarse |
| Propagar el JWT del usuario | No sirve para la revalidación cada 60 s de RNF-04, que no tiene un usuario detrás |
| Credenciales de cliente (*client credentials*) de Keycloak | **Elegida.** Cada servicio que llama tiene un cliente confidencial y pide su propio token; el servicio llamado lo valida igual que los de usuario |

## Decisión tomada

1. **Opción B.** Un API Gateway con Spring Cloud Gateway, entrada única para el cliente web Angular y el cliente móvil. Cada solicitud pasa por tres pasos, en este orden:
   1. **Validación del JWT**: firma con las claves JWKS de Keycloak en caché, expiración y emisor. Sin token o con un token inválido responde 401; en una ruta no permitida, 403. El rol de cada operación lo comprueba el servicio, que además verifica si el usuario es dueño del recurso.
   2. **Cuota de solicitudes**: Bucket4j en memoria, por usuario (claim `sub`) en `/api/**` y por IP en `/auth/**`, con respuesta 429 y cabecera `Retry-After`. El `RequestRateLimiter` de Spring Cloud Gateway necesita Redis, por eso la cuota es un filtro global propio.
   3. **Enrutamiento por prefijo**: `/auth/**` a Keycloak, y `/api/v1/convocatorias/**`, `/api/v1/postulaciones/**`, `/api/v1/evaluaciones/**`, `/api/v1/ayudantias/**` y `/api/v1/notificaciones/**` a su servicio, con un disyuntor por servicio, 3 s de espera y una respuesta 503 si el servicio no responde. Solo los GET se reintentan.

   Elegibilidad no se expone. Todos los errores del gateway usan RFC 9457. El gateway termina TLS en el despliegue (RNF-08) y reenvía el JWT sin cambios.
2. **Una sola instancia del gateway** en E2 a E4, con comprobación de salud y reinicio automático del contenedor. Si la carga obliga a escalarlo, la cuota pasa a Redis con un ADR nuevo antes de levantar la segunda instancia.
3. **Cifra de partida de la cuota** (observación 4 de Angello):
   - Una postulación desde la web hace unas 10 llamadas al API (convocatorias, detalle, envío y consultas de estado) en unos 2 minutos: alrededor de 5 solicitudes por minuto.
   - Cuota por usuario: **60 solicitudes por minuto con ráfaga de 20**. Es 12 veces el uso normal, así que un usuario legítimo no la alcanza, y frena a un cliente en bucle a 1 solicitud por segundo.
   - Con los 100 usuarios de RNF-02, el gateway deja pasar como máximo 100 solicitudes por segundo; el uso esperado es de unas 8 por segundo. La PE-U2 debe confirmar que Postulaciones sostiene ese máximo o bajar la cuota.
   - Cuota por IP en `/auth/**`: **120 por minuto con ráfaga de 30**. Es más alta porque los estudiantes del campus pueden salir por la misma IP; los intentos de contraseña por usuario los limita la protección de Keycloak (bloqueo temporal tras 5 fallos).
4. **Cliente móvil Ionic + Angular + Capacitor**, como APK de Android. Consume el mismo contrato REST por el gateway. Su alcance es el del estudiante o ayudante: estado de la postulación, planificación, sesiones con evidencias y bandeja de avisos. iOS queda fuera por el costo de la cuenta de desarrollador.
5. **Keycloak como proveedor de identidad**, contenedor de plataforma con su base `bd-identidad`:
   - Realm `sgac` con los 6 roles de RNF-06 como roles de realm. «Ayudante» no es un rol: es un estudiante con una ayudantía registrada en Seguimiento.
   - Los roles viajan en `realm_access.roles` y la identidad en `sub`.
   - Keycloak sirve todo bajo `/auth`, así que el gateway enruta `/auth/**` sin quitar el prefijo. El emisor de los tokens es fijo (`http://localhost:8080/auth/realms/sgac` en la PoC) y cada servicio descarga el JWKS por la red interna, sin consultar el *discovery*.
   - El token de acceso dura 5 minutos y se renueva con el *refresh token* mientras la sesión no pase 30 minutos sin uso.
6. **Tokens entre servicios** con credenciales de cliente de Keycloak para I-05 e I-07. Se implementa en la Semana 7, junto con esas llamadas; los secretos de los clientes se inyectan por variables de entorno.

Interacciones nuevas del C4: I-14 (persona → móvil), I-15 e I-16 (clientes → gateway), I-17 (gateway → Keycloak, inicio de sesión), I-18 (gateway → Keycloak, JWKS; los servicios lo consultan igual por la red interna) e I-19 (gateway → Notificaciones). I-02 a I-04 pasan a ser el tramo entre el gateway y cada servicio.

## Consecuencias

- Positivas:
  - Autenticación, TLS, CORS y cuota se aplican en un solo punto y se prueban con la matriz de RNF-06.
  - Los clientes no conocen la topología interna, así que un servicio puede moverse o actualizarse sin cambiar los clientes (RNF-11).
  - Con las claves en caché, el gateway y los servicios siguen validando tokens vigentes aunque Keycloak no esté disponible; solo falla el inicio de sesión (comprobado en la PoC).
  - Ningún valor secreto queda en el código ni en el realm exportado.
- Negativas:
  - El gateway y Keycloak son dos contenedores más que desplegar, respaldar (RNF-05) y vigilar. Si el gateway cae, nadie entra: dependen de la comprobación de salud y del reinicio automático.
  - Una sola instancia limita la capacidad del gateway; escalarlo exige mover la cuota a Redis.
  - Hay un salto de red más en I-02; su latencia se medirá en la PE-U2 frente a RNF-01.
  - El emisor depende de la URL pública: si cambia el puerto o el dominio, cambian `KC_HOSTNAME` y `SGAC_ISSUER_EXTERNO` a la vez.
  - Un token revocado sigue siendo válido hasta que expira (5 minutos como máximo).

## Requisitos relacionados

RF-05, RF-09, RF-10; RNF-01, RNF-02, RNF-03, RNF-05, RNF-06, RNF-08, RNF-11, RNF-12.

## Referencias

1. ADR-001 y ADR-002 del SGAC: `docs/adr/`.
2. ADR-003 (descomposición) y ADR-007 (stack): `docs/adr/`.
3. Revisión de Angello Mendoza, 29-11-2026: https://github.com/jcedenoi4/FORM-TL-02/blob/main/docs/evidencias/angello/revision-angello-darwin-2026-11-29.md
4. Implementación: `gateway/` e `infra/keycloak/realm-sgac.json`.
5. Acuerdo técnico de E2: `docs/acuerdos/acuerdo-tecnico-e2.md`.
