# syntax=docker/dockerfile:1.7
# FinPulse AI — backend (Spring Boot 4.2 / Java 25). Contexto: backend/

# ---------- build ----------
FROM eclipse-temurin:25-jdk-alpine AS build
WORKDIR /workspace

# Dependências primeiro: só baixam de novo quando o pom.xml muda (cache de camada + cache do ~/.m2).
COPY .mvn/ .mvn/
COPY mvnw pom.xml ./
RUN --mount=type=cache,target=/root/.m2 chmod +x mvnw && ./mvnw -B -q dependency:go-offline

COPY src/main/ src/main/
# Testes ficam fora da imagem (exigem Docker/Testcontainers): rode ./mvnw verify antes do build.
RUN --mount=type=cache,target=/root/.m2 ./mvnw -B -q package -Dmaven.test.skip=true \
    && cp target/finpulse-backend-*.jar app.jar \
    && java -Djarmode=tools -jar app.jar extract --layers --destination extracted

# ---------- runtime ----------
FROM eclipse-temurin:25-jre-alpine
RUN addgroup -S finpulse && adduser -S -G finpulse -H -s /sbin/nologin finpulse
WORKDIR /app

# Camadas do Spring Boot, da que menos muda para a que mais muda.
COPY --from=build /workspace/extracted/dependencies/ ./
COPY --from=build /workspace/extracted/spring-boot-loader/ ./
COPY --from=build /workspace/extracted/snapshot-dependencies/ ./
COPY --from=build /workspace/extracted/application/ ./

USER finpulse
# Heap proporcional ao limite de memória do contêiner; OOM derruba o processo (o compose reinicia).
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=70.0 -XX:+ExitOnOutOfMemoryError"
EXPOSE 8080

HEALTHCHECK --interval=10s --timeout=3s --start-period=90s --retries=6 \
    CMD wget -qO- http://127.0.0.1:8080/actuator/health | grep -q '"status":"UP"' || exit 1

ENTRYPOINT ["java", "-jar", "app.jar"]
