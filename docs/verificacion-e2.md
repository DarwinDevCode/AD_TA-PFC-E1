# Verificación de calidad de E2

## Corte de trabajo del 3 de diciembre de 2026

| Comprobación | Resultado | Evidencia o dependencia |
| --- | --- | --- |
| Compose de infraestructura | Verificado en local | Tres PostgreSQL y RabbitMQ saludables, sin puertos publicados al host. PostgreSQL 17.7 y RabbitMQ 4.2.2-management fueron versiones de prueba. [PR #64](https://github.com/DarwinDevCode/AD_TA-PFC-E1/pull/64). |
| Imagen y aislamiento de Postulaciones | Verificado en Compose de prueba | Cinco contenedores saludables, sin puertos publicados. Postulaciones arrancó en Java 21 como UID 10001, resolvió su base y no resolvió bd-identidad ni bd-notificaciones. Su API devolvió 401 sin token. Se usó una configuración local de identidad de prueba, sin Keycloak activo. |
| Secciones de Desarrollo y Calidad | Compilación local | Las secciones 23, 24, 25, 27 y 28 se incluyeron temporalmente en una copia del documento base. pdfLaTeX y Biber generaron 39 páginas sin referencias indefinidas. |
| API y outbox de Postulaciones | Verificado contra infraestructura de prueba | Siete pruebas con PostgreSQL, RabbitMQ y JWT simulados. Durante una caída del broker el alta respondió 201. El evento se publicó y quedó confirmado al recuperarlo. |
| Conformidad REST y eventos | Verificación parcial | El borrador de OpenAPI 3.0.3 de la PR #62 pasó validación formal. En la PR #59 validaron el esquema Draft 2020-12 y su ejemplo. Falta comparar las respuestas de la PoC con los contratos congelados. |
| Compose de ocho contenedores | Verificado | Arranque de las ramas de #64, #66, #69 y #79 en una copia limpia. El wrapper de #69 requirió LF para construir en Linux. |
| Regeneración del PDF de E2 | Pendiente | Verificar desde un clon limpio luego de integrar las secciones finales. |
| Revisión de secretos | Comprobación preliminar | El historial disponible no registró archivos .env ni coincidencias con cinco patrones (tokens GitHub y OpenAI, identificadores AWS, claves privadas y URL de bases o broker con contraseña). Repetir la revisión tras la integración. |

## Prueba de aceptación

Ejecutar scripts/verificar-poc.sh con Bash, curl y jq contra una PoC de
pruebas. El script crea convocatorias y postulaciones sintéticas. Exportar
SGAC_TOKEN_COORDINADOR y SGAC_TOKEN_ESTUDIANTE con tokens efímeros
de usuarios de prueba; SGAC_URL apunta al Gateway y su valor local
predeterminado es http://127.0.0.1:8080. Los tokens deben quedar fuera de
las capturas y del historial de comandos. La prueba espera un aviso
asociado a la misma postulación.

Queda pendiente repetir el ensayo desde main después de integrar las ramas.

## Corrida local de aceptación

La segunda corrida local levantó ocho contenedores saludables con el wrapper de Notificaciones en LF. El script de aceptación pasó con 401, 200, 201, 404, 409 y 422 y recuperó el aviso vinculado a la postulación. El script envía JSON por la entrada estándar de curl para funcionar en Git Bash.

Se aplicó el acuerdo técnico a RF-05a/RF-05b y se registraron los resultados de resiliencia y deduplicación observados por Darwin.
