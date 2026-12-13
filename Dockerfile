# syntax=docker/dockerfile:1

# ---- Build stage: uses the committed Maven wrapper, so the image needs no
#      global Maven and the build is reproducible from Maven Central alone. ----
FROM eclipse-temurin:17-jdk-jammy AS build
WORKDIR /app

# Resolve dependencies first for a cacheable layer (only re-runs when pom changes).
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN ./mvnw -B -q dependency:go-offline

# Build the fat jar.
COPY src/ src/
RUN ./mvnw -B -q -DskipTests clean package

# ---- Runtime stage: small JRE image, non-root user, no extra packages. ----
FROM eclipse-temurin:17-jre-jammy
WORKDIR /app

# Non-root user (needs no network, unlike apt).
RUN groupadd -r app && useradd -r -g app app

COPY --from=build /app/target/llm-gateway.jar app.jar

EXPOSE 8090
USER app
ENV JAVA_OPTS=""

# Dependency-free liveness probe: succeeds once the port accepts connections.
HEALTHCHECK --interval=15s --timeout=3s --start-period=40s --retries=3 \
    CMD bash -c 'exec 3<>/dev/tcp/127.0.0.1/8090' || exit 1

ENTRYPOINT ["sh", "-c", "exec java $JAVA_OPTS -jar app.jar"]
