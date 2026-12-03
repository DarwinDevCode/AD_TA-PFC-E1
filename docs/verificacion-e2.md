# Verificación de calidad de E2

## Corte de trabajo del 3 de diciembre de 2026

| Comprobación | Resultado | Evidencia o dependencia |
| --- | --- | --- |
| Compose de infraestructura | Verificado en local | Tres PostgreSQL y RabbitMQ saludables, sin puertos publicados al host. PostgreSQL 17.7 y RabbitMQ 4.2.2-management fueron versiones de prueba. [PR #64](https://github.com/DarwinDevCode/AD_TA-PFC-E1/pull/64). |
| Aislamiento | Verificación parcial | Desde bd-postulaciones no se resolvieron bd-identidad ni bd-notificaciones. Queda probar desde Postulaciones cuando esté conectado a las redes definitivas. |
| Sección de contenerización | Compilación local | Sección 23 incluida de forma temporal en una copia del documento base; pdfLaTeX y Biber generaron 36 páginas sin referencias indefinidas. |
| API y outbox de Postulaciones | Verificado contra infraestructura de prueba | Siete pruebas con PostgreSQL, RabbitMQ y JWT simulados. Durante una caída del broker el alta respondió 201. El evento se publicó y quedó confirmado al recuperarlo. |
| Conformidad REST y eventos | Pendiente | Comparar la PoC con la versión congelada de OpenAPI y JSON Schema, en revisión en las PR #62 y #59. |
| Compose de ocho contenedores | Pendiente | Incorporar las fichas y artefactos de Gateway, Keycloak y Notificaciones. |
| Regeneración del PDF de E2 | Pendiente | Verificar desde un clon limpio luego de integrar las secciones finales. |
| Revisión de secretos | Pendiente en el historial completo | La configuración de infraestructura usa variables vacías en .env.example y credenciales efímeras durante la prueba. |

## Prueba de aceptación

Ejecutar scripts/verificar-poc.sh con Bash, curl y jq contra una PoC de
pruebas. El script crea convocatorias y postulaciones sintéticas. Exportar
SGAC_TOKEN_COORDINADOR y SGAC_TOKEN_ESTUDIANTE con tokens efímeros
de usuarios de prueba; SGAC_URL apunta al Gateway y su valor local
predeterminado es http://127.0.0.1:8080. Los tokens deben quedar fuera de
las capturas y del historial de comandos. La prueba espera un aviso
asociado a la misma postulación.

Queda pendiente registrar los resultados de la ejecución del flujo completo
y los responsables de los hallazgos que aparezcan.
