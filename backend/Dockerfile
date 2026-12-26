# syntax=docker/dockerfile:1.7
# Java 25 (JDK 25 LTS) is mandatory for build and runtime. Targets: "api" (platform-api) and "worker" (media-worker).
FROM maven:3.10.2-eclipse-temurin-27 AS build
WORKDIR /src
COPY pom.xml .
COPY media-contracts/pom.xml media-contracts/
COPY platform-api/pom.xml platform-api/
COPY media-worker/pom.xml media-worker/
RUN --mount=type=cache,target=/root/.m2 mvn -B -q dependency:go-offline -DskipTests || true
COPY . .
RUN --mount=type=cache,target=/root/.m2 mvn -B -q package -DskipTests \
 && for m in platform-api media-worker; do \
      mkdir -p /layers/$m && java -Djarmode=tools -jar $m/target/$m.jar extract --layers --launcher --destination /layers/$m; \
    done

FROM eclipse-temurin:25-jre-noble AS api
RUN groupadd --system app && useradd --system --gid app --home /app app
WORKDIR /app
COPY --from=build /layers/platform-api/dependencies/ ./
COPY --from=build /layers/platform-api/spring-boot-loader/ ./
COPY --from=build /layers/platform-api/snapshot-dependencies/ ./
COPY --from=build /layers/platform-api/application/ ./
USER app
EXPOSE 8080 8081
ENV JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=75 -XX:+ExitOnOutOfMemoryError" LOG_FORMAT=ecs
HEALTHCHECK --interval=15s --timeout=3s --start-period=60s CMD wget -qO- http://localhost:8081/actuator/health/liveness || exit 1
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]

FROM eclipse-temurin:25-jre-noble AS worker
# FFmpeg from Ubuntu (LGPL/GPL build; see docs/license-matrix.md). Untrusted media is processed as an unprivileged user.
RUN apt-get update && apt-get install -y --no-install-recommends ffmpeg wget && rm -rf /var/lib/apt/lists/* \
 && groupadd --system app && useradd --system --gid app --home /app app && mkdir -p /work && chown app:app /work
WORKDIR /app
COPY --from=build /layers/media-worker/dependencies/ ./
COPY --from=build /layers/media-worker/spring-boot-loader/ ./
COPY --from=build /layers/media-worker/snapshot-dependencies/ ./
COPY --from=build /layers/media-worker/application/ ./
USER app
ENV WORKER_TMP=/work JAVA_TOOL_OPTIONS="-XX:MaxRAMPercentage=50 -XX:+ExitOnOutOfMemoryError" LOG_FORMAT=ecs
EXPOSE 8090
HEALTHCHECK --interval=15s --timeout=3s --start-period=60s CMD wget -qO- http://localhost:8090/actuator/health/liveness || exit 1
ENTRYPOINT ["java", "org.springframework.boot.loader.launch.JarLauncher"]
