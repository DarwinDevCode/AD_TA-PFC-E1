FROM eclipse-temurin:21.0.12_8-jdk-noble AS construccion
WORKDIR /build
COPY .mvn .mvn
COPY mvnw pom.xml ./
RUN chmod +x mvnw && ./mvnw -B -q dependency:go-offline
COPY main main
RUN ./mvnw -B -q -DskipTests package

FROM eclipse-temurin:21.0.12_8-jre-noble
RUN apt-get update \
    && apt-get install -y --no-install-recommends curl \
    && rm -rf /var/lib/apt/lists/* \
    && useradd --system --uid 10001 --no-create-home evaluaciones
WORKDIR /app
COPY --from=construccion /build/target/evaluaciones.jar app.jar
USER evaluaciones
EXPOSE 8080
HEALTHCHECK --interval=10s --timeout=3s --start-period=40s --retries=3 \
    CMD curl -fsS http://127.0.0.1:8080/actuator/health || exit 1
ENTRYPOINT ["java", "-jar", "app.jar"]
