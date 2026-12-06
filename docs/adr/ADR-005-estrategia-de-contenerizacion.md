# ADR-005: Estrategia de contenerización

## Estado

Propuesto. La infraestructura queda en docker-compose.yml y compose.poc.yml agrega Gateway, Keycloak, Postulaciones y Notificaciones con las versiones, rutas de salud y dependencias del acuerdo técnico del 4 de diciembre. La aceptación del ADR queda pendiente de confirmación del equipo.

## Contexto

La PoC de E2 reúne Gateway, Keycloak, Postulaciones, Notificaciones, RabbitMQ y tres bases PostgreSQL. El despliegue debe ser reproducible desde un clon limpio y separar las credenciales y los datos de cada servicio.

## Opciones y decisión propuesta

| Aspecto | Alternativas | Decisión |
| --- | --- | --- |
| Imágenes Java | JDK en una etapa o construcción y ejecución separadas | Compilar con Java 21 y Maven Wrapper. Copiar el artefacto a una imagen JRE con usuario sin privilegios y la herramienta del chequeo de salud. |
| Persistencia | Instancia compartida con bases lógicas o PostgreSQL separado | Un contenedor y volumen por dueño de datos: Identidad, Postulaciones y Notificaciones. RabbitMQ conserva sus datos en un volumen propio. |
| Redes | Una red compartida o redes de datos separadas | Usar la red de servicios para los procesos que se comunican entre sí y una red interna por base. Conectar cada base solo con su dueño. Solo Gateway publica un puerto en la PoC completa. |
| Salud y arranque | Orden de creación o dependencias con salud | PostgreSQL usa pg_isready y RabbitMQ comprueba sus listeners. Gateway, Postulaciones y Notificaciones usan Actuator y Keycloak usa el endpoint de disponibilidad del puerto de gestión. Keycloak, Postulaciones y Notificaciones esperan a su base. Notificaciones espera también a RabbitMQ. Gateway espera a Keycloak y conserva su respuesta 503 ante una caída de sus destinos. Postulaciones puede arrancar y guardar eventos en el outbox aunque RabbitMQ no esté disponible. |
| Secretos | Variables locales o Docker secrets | Inyectar credenciales locales por servicio mediante un .env ignorado; .env.example enumera las variables. La gestión de secretos de producción se evaluará para otro entorno. |

## Consecuencias

El aislamiento limita el acceso cruzado y permite restaurar las bases por separado. Tres instancias de PostgreSQL consumen más recursos que una compartida. Los chequeos de salud comprueban el arranque; el flujo funcional debe verificarse a través del Gateway. Quien administra Docker puede consultar las credenciales inyectadas por entorno.

## Verificación del 4 de diciembre

La prueba desde copias limpias de las ramas de Gateway y Postulaciones levantó siete contenedores saludables. Solo Gateway publicó un puerto. Desde Postulaciones se resolvió su base y no se resolvieron las de Identidad y Notificaciones. A través de Gateway se obtuvieron tokens de Keycloak, se creó una postulación (201), se consultó el mismo registro (200) y se rechazó un duplicado (409). La ruta de Notificaciones devolvió 503 mientras su servicio estaba ausente.

## Evidencia pendiente

Darwin verificó los ocho contenedores y la entrega del aviso en la prueba del 5 de diciembre. Los resultados se recogen en gateway/README.md de la PR #79.
