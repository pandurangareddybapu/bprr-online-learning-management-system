# Java 25 compatibility matrix

Java 25 (JDK 25 LTS) is the mandatory baseline for development, CI, tests, container images and production.
The Maven build enforces it (`maven-enforcer-plugin`, `requireJavaVersion [25,)`) and compiles with `--release 25`.
Do not downgrade to Java 21 without explicit approval.

## Verified toolchain

| Item | Version | How verified |
|---|---|---|
| JDK (build, tests) | Eclipse Temurin 25.0.1+8 LTS | Local build and full test suite (unit, Spring Modulith verification, PostgreSQL integration, real FFmpeg pipeline) |
| JDK (runtime image) | `eclipse-temurin:25-jre-noble` | Dockerfile targets `api` and `worker` |
| CI | `actions/setup-java` Temurin 25 (matrix ready for more vendors) | `.github/workflows/ci.yml`; `java -version` captured as an artifact |
| Maven | 3.9.11 | Enforcer requires ≥ 3.9 |

## Backend dependency baseline

All versions are managed by the Spring Boot 4.2.1 BOM unless noted. Spring Boot 4.x documents Java 25 support; each row
below was exercised on JDK 25 by the test suite.

| Dependency | Version | Notes |
|---|---|---|
| Spring Boot | 4.2.1 | Modular starters (`spring-boot-starter-webmvc`, `-rabbitmq`, `-opentelemetry`, ...) |
| Spring Framework | 7.1.1 | |
| Spring Security | 7.2.1 | OAuth2 resource server (JWT, Keycloak) |
| Spring Data (release train) | 2026.1.1 | JPA repositories |
| Hibernate ORM | 7.4.18.Final | `ddl-auto=validate` against Flyway schema; native PostgreSQL arrays and JSONB |
| Hibernate Validator | 9.1.6.Final | |
| Flyway | 12.11.0 (+ `flyway-database-postgresql`) | |
| PostgreSQL JDBC | 42.7.15 | Server tested: PostgreSQL 16 (local), 17 (compose/Testcontainers image) |
| HikariCP | 7.1.0 | |
| Jackson | 3.1.9 (`tools.jackson`) | Jackson 3 defaults differ: `FAIL_ON_NULL_FOR_PRIMITIVES` disabled explicitly |
| Spring AMQP / RabbitMQ client | 4.2.1 / 5.37.1 | Quorum queues with dead-lettering |
| Lettuce (Redis/Valkey) | 7.8.0 | Cache + rate limiter |
| Spring Modulith | 2.2.0 | Module verification test, JDBC event publication registry (transactional outbox) |
| springdoc-openapi | 3.3.0 | OpenAPI 3 at `/v3/api-docs` (outside Boot BOM, Boot 4 line) |
| AWS SDK for Java v2 (S3) | 2.61.3 | Apache HTTP client; checksum mode `WHEN_REQUIRED` for SeaweedFS compatibility |
| Micrometer / Tracing | 1.18.1 / 1.8.1 | Prometheus registry, OTLP traces |
| OpenTelemetry SDK | 1.68.0 | Via `spring-boot-starter-opentelemetry` |
| Tomcat (embedded) | 11.0.30 | Virtual threads enabled (`spring.threads.virtual.enabled`) |
| JUnit Jupiter | 6.1.3 | |
| Mockito / Byte Buddy | 5.24.0 / 1.18.17 | Byte Buddy ≥ 1.17 is required for Java 25 class files |
| Testcontainers | 2.0.5 | `testcontainers-postgresql`; tests can alternatively use `TEST_DB_URL` |
| ArchUnit (via Modulith) | 1.5.1 | Detects Java 25 class files |
| CycloneDX Maven plugin | 2.9.3 | Aggregate SBOM (`backend/target/classes/META-INF/sbom/application.cdx.json`) |

## Not adopted (and why)

| Item | Decision |
|---|---|
| Spring Cloud Gateway | Not included: the Spring Cloud release train for Boot 4.2 must be confirmed against official docs before adoption. Edge routing/rate limiting is done by NGINX/ingress, with application-level rate limiting in the API. |
| Kafka | RabbitMQ chosen for the media job/result workload (per-message acks, DLQ, modest throughput). Kafka can be introduced for analytics/CDC streams later. |
| Temporal | Not required yet: long-running flows (media processing, payouts, subscriptions) use the outbox + idempotent state machines + schedulers. |
| ClickHouse | Deferred until analytics volume justifies it; reporting runs as read-only SQL on PostgreSQL. |

## Front-end and mobile toolchain

| Item | Version |
|---|---|
| Node.js | 22 LTS |
| TypeScript | 5.9.3 |
| Next.js / React | 16.5.3 / 19.3.1 |
| Tailwind CSS | 4.3.5 |
| TanStack Query / Zustand / React Hook Form / Zod | 5.108 / 5.1 / 7.93 / 4.6 |
| oidc-client-ts | 3.5.0 |
| Shaka Player | 5.3.9 |
| Expo SDK / React Native | 58.1.4 / 0.88.2 (versions resolved with `expo install` against the SDK compatibility table) |

## Re-verification procedure (every upgrade)

1. Bump versions on a branch; run `mvn -B verify` on JDK 25 (CI does this on every PR).
2. Check the Modulith verification test and the end-to-end marketplace flow test (`MarketplaceFlowIT`).
3. Review the generated SBOM and Trivy results; update this matrix with the tested JDK vendor/build.
