# Architecture

API-first **modular monolith** (Java 25, Spring Boot 4, Spring Modulith) with an **independently scalable media subsystem**.
Microservices are extracted only when load, ownership or deployment cadence justifies it; module boundaries are enforced
today so that extraction is a packaging change, not a rewrite.

## System context (C4 level 1)

```mermaid
flowchart LR
  learner([Learner]) -->|web / Android / iOS| lms[Online Learning Marketplace]
  instructor([Instructor]) -->|web studio / mobile| lms
  admin([Administrator]) -->|admin console| lms
  lms -->|OIDC, MFA| kc[Keycloak]
  lms -->|orders, refunds, webhooks| pay[Razorpay / payment provider]
  lms -->|payouts| payx[RazorpayX / payout provider]
  lms -->|email| smtp[SMTP relay]
  lms -->|push| push[Expo push -> FCM / APNs]
  lms -->|HLS segments| cdn[CDN / edge cache]
```

## Containers (C4 level 2)

```mermaid
flowchart TB
  subgraph Clients
    web[Next.js web app<br/>SSR catalog + SPA areas]
    mobile[Expo / React Native app]
  end
  edge[Ingress / NGINX<br/>TLS, WAF, edge rate limit]
  api[Platform API<br/>Spring Boot modular monolith]
  worker[Media workers<br/>FFmpeg, ClamAV client]
  pg[(PostgreSQL<br/>source of truth)]
  cache[(Valkey/Redis<br/>cache, rate limits)]
  os[(OpenSearch<br/>catalog search)]
  mq[[RabbitMQ<br/>media jobs/results + DLQ]]
  s3[(SeaweedFS / S3<br/>private media)]
  kc[Keycloak]
  obs[Prometheus, Grafana, OTel]
  web --> edge
  mobile --> edge
  edge --> web
  edge --> api
  web -. PKCE .-> kc
  mobile -. PKCE .-> kc
  api --> pg & cache & os & mq & s3
  api -. JWKS .-> kc
  worker --> mq & s3
  web -. presigned PUT .-> s3
  api & worker --> obs
```

## Modules (C4 level 3)

Each top-level package under `com.bprr.lms` is a Spring Modulith application module. Only types in a module's root package are
public; everything under `internal` is private and enforced by `ModularityTest` (no cycles, no internal access).

| Module | Owns | Publishes | Depends on |
|---|---|---|---|
| `shared` (open) | base entity, UUIDv7, money, errors, paging, correlation ids, rate limiting, audit event | `AuditEvent` | - |
| `identity` | users, roles, permissions, learner profiles, JWT -> platform user mapping, MFA enforcement | `UserAccountDeleted` | shared |
| `instructor` | instructor onboarding, approval, payout account tokens | `InstructorApproved/Rejected` | identity |
| `governance` | audit log, moderation cases | - | shared |
| `media` | upload sessions, assets, processing jobs, renditions, subtitles, signed HLS delivery | `MediaAssetReady/Failed` | shared |
| `catalog` | categories, courses, sections, lessons, resources, versions, publishing workflow, search | `CoursePublished/Rejected/...` | media, instructor, governance |
| `payment` | payments, webhooks, provider adapters (Razorpay, sandbox) | `PaymentCaptured/Failed`, `RefundSettled` | shared |
| `subscription` | plans, entitlement rules, subscriptions, renewals, grace periods | `SubscriptionActivated/...` | payment |
| `learning` | enrollments, entitlements, access checks, progress, watch events, bookmarks, paths | `EnrollmentCreated`, `CourseLessonsCompleted` | catalog, media, subscription |
| `assessment` | quizzes/exams/assignments, grading, certificates | `CertificateIssued`, `SubmissionGraded` | learning, catalog, identity, instructor |
| `commerce` | cart, bundles, coupons, promotions, pricing, orders, refunds | `OrderPaid`, `OrderRefunded`, `RefundDecided` | catalog, learning, payment |
| `revenue` | commission rules, instructor ledger, subscription revenue share, payouts, reconciliation | `PayoutStatusChanged` | commerce, instructor, learning, subscription |
| `engagement` | reviews/ratings, announcements | `ReviewPosted`, `AnnouncementPosted` | catalog, learning, identity |
| `notification` | in-app notifications, email, push, preferences, device tokens | - | (listens to most modules) |
| `analytics` | read-only reporting SQL (admin KPIs, MRR, instructor analytics) | - | shared |

Dependency inversion keeps the graph acyclic, e.g. `instructor` defines the `PayoutAccountRegistrar` port that `revenue`
implements; `media` knows nothing about courses (catalog verifies ownership before asking media for an upload session).
Spring Modulith also renders PlantUML/C4 component diagrams into `backend/platform-api/target/spring-modulith-docs/` on every test run.

## Integration style

* **Synchronous, in-process calls** through module APIs for queries and commands that need an immediate answer.
* **Domain events** for reactions in other modules. Cross-module listeners are `@ApplicationModuleListener`s: they run after commit,
  asynchronously, and are recorded in the **event publication registry** (`event_publication` table) - a transactional outbox.
  Incomplete publications are resubmitted on restart; every listener is idempotent (unique keys on ledger references,
  notification dedupe keys, idempotency checks on captures/refunds).
* **RabbitMQ** only where work leaves the process (media worker). Quorum queues, persistent messages, dead-letter queues.

## Key flows

### Upload, processing and playback

```mermaid
sequenceDiagram
  autonumber
  participant I as Instructor (web)
  participant API as Platform API
  participant S3 as Object storage (private)
  participant MQ as RabbitMQ
  participant W as Media worker
  I->>API: POST /studio/courses/{id}/uploads (purpose, name, type, size)
  API->>API: verify course ownership, MIME/extension allow-list, size, quota
  API->>S3: CreateMultipartUpload
  API-->>I: sessionId, partSize, totalParts
  loop each missing part (resumable)
    I->>API: POST /studio/uploads/{id}/parts
    API-->>I: presigned PUT URLs (30 min)
    I->>S3: PUT part
  end
  I->>API: POST /studio/uploads/{id}/complete
  API->>S3: ListParts + CompleteMultipartUpload, HEAD size, read magic bytes
  API->>API: job row + MediaJobQueued (same tx, outbox)
  API-)MQ: media.job (after commit)
  MQ-)W: job (prefetch 1)
  W->>S3: download source
  W->>W: signature check, ClamAV scan, ffprobe validation
  W->>W: FFmpeg ladder (<= source height), HLS, thumbnail
  W->>S3: upload segments, then master.m3u8
  W-)MQ: media.result
  MQ-)API: result (idempotent apply; retry with backoff or DLQ)
  API->>API: asset READY -> lesson READY (event)
  Note over API: Learner requests lesson: entitlement check -> HMAC-signed, user-bound, 2h token
```

### Checkout and payment

```mermaid
sequenceDiagram
  autonumber
  participant L as Learner
  participant API as Platform API
  participant P as Payment provider
  L->>API: POST /checkout (Idempotency-Key)
  API->>API: price (promotions, coupon, GST), order PENDING_PAYMENT
  API->>P: create order
  API-->>L: provider order id + public key
  L->>P: hosted checkout (card/UPI never touch our servers)
  P-->>L: payment id + signature
  L->>API: POST /payments/{id}/confirm (HMAC verified)
  P-)API: webhook payment.captured (signature verified, de-duplicated)
  API->>API: PaymentCaptured (exactly-once effect)
  API->>API: order PAID, coupon redemption, entitlements, ledger credits (held 30 days), receipt email
```

Pending orders whose callbacks/webhooks are lost are reconciled every 5 minutes against the provider.

### Refunds and earnings

Refund requests inside the policy (30 days, <= 30% progress) are auto-approved; others go to the admin queue. Approval
calls the provider; `RefundSettled` revokes the specific entitlement, marks items refunded and books a `REFUND_DEBIT`
against the same hold bucket as the original sale credit. Payouts sweep available balances above the minimum through the
payout provider and are reconciled every 30 minutes (failed payouts are reversed in the ledger).

## Repository layout

```
backend/            Maven multi-module (Java 25)
  media-contracts/  versioned job/result messages + file signature sniffing (no framework deps)
  platform-api/     modular monolith (Flyway migrations in src/main/resources/db/migration)
  media-worker/     FFmpeg/HLS worker
packages/api-client typed TS client, formatting and resumable upload, shared by web and mobile
web/                Next.js app (storefront, learner, studio, admin)
mobile/             Expo app (learner + instructor companion)
infra/              Keycloak realm, NGINX, Helm chart, OpenTofu, observability, demo seed
docs/               this documentation
```
