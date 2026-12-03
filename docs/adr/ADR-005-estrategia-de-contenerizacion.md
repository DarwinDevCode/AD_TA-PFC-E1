# ADR-005: Estrategia de contenerización

## Estado

Propuesto. La topología de infraestructura está en Compose. El acuerdo técnico y las fichas de los contenedores de aplicación deben confirmar versiones, rutas de salud y orden de arranque.

## Contexto

La PoC de E2 reúne Gateway, Keycloak, Postulaciones, Notificaciones, RabbitMQ y tres bases PostgreSQL. El despliegue debe ser reproducible desde un clon limpio y separar las credenciales y los datos de cada servicio.

## Opciones y decisión propuesta

| Aspecto | Alternativas | Decisión |
| --- | --- | --- |
| Imágenes Java | JDK en una etapa o construcción y ejecución separadas | Compilar con Java 21 y Maven Wrapper. Copiar el artefacto a una imagen JRE con usuario sin privilegios y la herramienta del chequeo de salud. |
| Persistencia | Instancia compartida con bases lógicas o PostgreSQL separado | Un contenedor y volumen por dueño de datos: Identidad, Postulaciones y Notificaciones. RabbitMQ conserva sus datos en un volumen propio. |
| Redes | Una red compartida o redes de datos separadas | Usar la red de servicios para los procesos que se comunican entre sí y una red interna por base. Conectar cada base solo con su dueño. Solo Gateway publica un puerto en la PoC completa. |
| Salud y arranque | Orden de creación o dependencias con salud | PostgreSQL usa pg_isready y RabbitMQ comprueba sus listeners. Los servicios Java usarán Actuator y la ficha de Keycloak definirá su comprobación. Las dependencias de arranque usarán service_healthy donde corresponda. |
| Secretos | Variables locales o Docker secrets | Inyectar credenciales locales por servicio mediante un .env ignorado; .env.example enumera las variables. La gestión de secretos de producción se evaluará para otro entorno. |

## Consecuencias

El aislamiento limita el acceso cruzado y permite restaurar las bases por separado. Tres instancias de PostgreSQL consumen más recursos que una compartida. Los chequeos de salud comprueban el arranque; el flujo funcional debe verificarse a través del Gateway. Quien administra Docker puede consultar las credenciales inyectadas por entorno.

## Evidencia pendiente

Verificar la inicialización de Keycloak y los tres servicios Java, las ocho instancias saludables y el aislamiento entre Postulaciones y la base de Notificaciones en un clon limpio.
