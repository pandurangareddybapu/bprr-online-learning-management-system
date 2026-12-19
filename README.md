# Online Learning Marketplace

A production-grade, multi-instructor video learning marketplace: instructors publish and sell courses, learners buy
courses or subscribe, watch adaptive HLS video, take assessments and earn certificates; administrators moderate, manage
finance and monitor the platform. Web, Android and iOS clients share one versioned API.

**Backend baseline: Java 25 (JDK 25 LTS)** with Spring Boot 4.2 - see [Java 25 compatibility](docs/java25-compatibility.md).

| Part | Tech | Path |
|---|---|---|
| Platform API | Java 25, Spring Boot 4.2, Spring Modulith 2.2, Spring Security (OIDC), JPA/Hibernate 7, Flyway, PostgreSQL | `backend/platform-api` |
| Media worker | Java 25, FFmpeg, HLS ladder, ClamAV client, RabbitMQ | `backend/media-worker` |
| Web | Next.js 16, React 19, TypeScript, Tailwind 4, TanStack Query, Zustand, React Hook Form + Zod, Shaka Player, oidc-client-ts | `web` |
| Mobile | Expo SDK 58, React Native, expo-router, expo-video, expo-auth-session | `mobile` |
| Shared client | Typed API client, formatting, resumable uploads | `packages/api-client` |
| Infra | Docker, docker compose, Keycloak, Valkey, OpenSearch, RabbitMQ, SeaweedFS, NGINX, Helm, OpenTofu, Prometheus/Grafana/OTel | `infra`, `docker-compose.yml` |

## Quick start (full stack)

Requires Docker with Compose v2.

```bash
cp .env.example .env
```

```bash
docker compose up -d --build
```

```bash
docker compose exec -T postgres psql -U lms -d lms < infra/seed/demo-catalog.sql
```

Open http://localhost. Demo accounts (local only): `admin@lms.local / Admin#2026dev`, `instructor@lms.local / Teach#2026dev`,
`learner@lms.local / Learn#2026dev`. The instructor account must apply at `/teach` and be approved in `/admin/instructors`.
Payments use the **sandbox provider** (simulated checkout); set `PAYMENT_PROVIDER=razorpay` and the Razorpay keys for real test-mode payments.

Useful URLs: API docs http://localhost/swagger-ui.html · Keycloak http://localhost:8180 · Mailpit http://localhost:8025 ·
RabbitMQ http://localhost:15672 · Grafana http://localhost:3001 (`docker compose --profile observability up -d`).

## Developing

Backend (JDK 25 + Maven 3.9; Docker for Testcontainers, or set `TEST_DB_URL` to a disposable PostgreSQL database):

```bash
cd backend && mvn verify
```

Web and shared client (Node 22):

```bash
npm ci && npm run typecheck && npm run lint -w web && npm run test -w web && npm run build -w web
```

Mobile:

```bash
cd mobile && npm ci && npm run typecheck && npm test && npx expo start
```

## What is tested

* `ModularityTest` - module boundaries (no cycles, no access to other modules' internals) and generated C4 component docs.
* `MarketplaceFlowIT` - end-to-end through HTTP, security, PostgreSQL and outbox listeners: instructor onboarding, authoring,
  upload + processing result, moderation, search, idempotent checkout with signature verification, forged webhook rejection,
  entitled HLS playback with token rewriting, progress -> certificate, review, commission (₹499 incl. GST -> ₹296.02 to the
  instructor at 30% commission), refund -> access revoked and commission reversed; subscription activation; failed payments.
* Unit tests for money/GST/allocation, pricing (promotions, scoped coupons, bundles), playback tokens, playlist rewriting,
  file-signature detection, filename sanitisation, payment signatures.
* `JobProcessorTest` - real FFmpeg transcode into an adaptive HLS ladder, corrupt/disguised input rejection, idempotent re-delivery.
* Web: unit tests for the API client and resumable upload; Playwright smoke tests (desktop + mobile viewport).
* Mobile: typecheck, Jest, full Android bundle export in CI.

## Documentation

* [Architecture](docs/architecture.md) - context/container/component views, module map, flows
* [Data model](docs/data-model.md) - ERD, constraints, idempotency, retention
* [API contract](docs/api.md) - conventions and endpoint catalogue (OpenAPI at `/v3/api-docs`)
* [Security & compliance](docs/security.md)
* [Operations](docs/operations.md) - SLOs, capacity assumptions, observability, deployment, DR, runbooks
* [Java 25 compatibility](docs/java25-compatibility.md) · [Licences](docs/license-matrix.md) · [Roadmap & status](docs/roadmap.md)
