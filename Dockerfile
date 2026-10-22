# Runtime image for load-test runs. Build the jar first: ./mvnw -B -DskipTests package
FROM eclipse-temurin:21.0.12.1_1-jre

RUN useradd --system --uid 10001 app && mkdir /diagnostics && chown app /diagnostics
USER app
WORKDIR /app
COPY target/ticketing-*.jar app.jar

EXPOSE 8080 8081
# JAVA_OPTS is set by compose.yaml so every run uses identical, recorded JVM flags.
ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar /app/app.jar"]
