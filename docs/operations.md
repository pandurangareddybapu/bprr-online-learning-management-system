# Operations: SLOs, capacity, observability, deployment and DR

> No capacity numbers below are measured claims. They are **planning assumptions** to be replaced by results from load,
> soak and spike tests against a production-like environment (see "Validation plan").

## Service level objectives (initial targets)

| SLI | Target (30-day window) | Measurement |
|---|---|---|
| API availability (non-5xx, excl. media) | 99.9% | `http_server_requests_seconds_count` by status |
| API latency | p95 < 300 ms, p99 < 800 ms (reads); p95 < 600 ms (writes) | Micrometer histograms |
| Catalog search latency | p95 < 250 ms | `uri=/api/v1/courses` |
| Video start time (manifest + first segment) | p90 < 2.5 s on 10 Mbps | client RUM (player events) + CDN logs |
| Playback grant issuance | p99 < 300 ms | `/api/v1/learn/lessons/{id}` |
| Upload completion -> READY | p90 < 2x video duration for <= 1080p | job timestamps (`video_processing_jobs`) |
| Transcode queue delay | p95 < 5 min | RabbitMQ ready-message age |
| Payment fulfilment (capture -> access) | p99 < 60 s | `orders.paid_at - payments.captured_at` |
| Data durability | RPO <= 5 min (PostgreSQL), RPO <= 24 h (media originals) | PITR / object replication |
| Recovery | RTO <= 1 h (application tier), <= 4 h (full region) | DR drills |

Alerting rules: `infra/prometheus/alerts.yml` (error-rate burn, latency, transcoding backlog, DLQ, webhook rejections).

## Capacity model (assumptions to validate)

| Driver | Assumption | Implication |
|---|---|---|
| Concurrent viewers | 5,000 at launch peak | ~5,000 x 3 Mbps avg ≈ 15 Gbps egress -> must be served by CDN; origin sees cache misses only |
| Segment requests | 6 s segments -> ~830 req/s per 5k viewers | CDN cacheable (immutable); origin HLS proxy sized for misses |
| API traffic | ~0.2 req/s per active learner (progress, heartbeats batched) | 1k RPS at 5k viewers -> 3-4 API pods (virtual threads) |
| Uploads | 200 instructors/day x 2 GB | ~400 GB/day ingest; direct-to-storage keeps API out of the data path |
| Transcoding | 1 h 1080p source ≈ 30-60 CPU-min with `veryfast` x264 per ladder | 2-vCPU workers: ~1 source-hour per worker-hour; autoscale on queue depth |
| Storage growth | originals + ~1.4x for HLS ladder | lifecycle policy to cold-tier originals after 90 days |
| Database | write-heavy tables: `watch_events`, `lesson_progress` | partition `watch_events` monthly; move telemetry to ClickHouse when > ~50M rows/month |

## Observability

* **Metrics**: Prometheus scrapes `api:8081/actuator/prometheus` and `worker:8090/actuator/prometheus`; business counters
  `lms_payments_*`, `lms_orders_*`, `lms_media_*`, `lms_playback_grants_total`, `lms_webhooks_*`, `lms_worker_job_duration_seconds`.
  Dashboard: `infra/grafana/dashboards/lms-overview.json`.
* **Traces**: OpenTelemetry (OTLP HTTP) from API and worker -> collector -> Tempo/Jaeger. Sampling via `TRACING_SAMPLING`.
* **Logs**: structured ECS JSON (`LOG_FORMAT=ecs`) to stdout -> Loki/ELK; every line carries `correlationId`, trace and span ids.
* **Modulith**: `/actuator/modulith` exposes the module graph; incomplete event publications are visible in `event_publication`.

## Deployment

* Environments: local (docker compose), CI, dev, test, staging, production. The same immutable images (tagged by git SHA,
  with SBOM and provenance) are promoted between environments; configuration differs only by env/secrets.
* Kubernetes via Helm (`infra/helm/lms`) and OpenTofu (`infra/opentofu`); GitOps (Argo CD) can watch the chart values per environment.
* Rolling updates with `maxUnavailable: 0`, readiness gates, PDBs, topology spread across zones; canary by running a second
  release with a weighted ingress (or Argo Rollouts) and comparing SLIs before promotion. Roll back by redeploying the previous SHA.
* Database migrations run on API start (Flyway) and must be backward compatible for one release (expand -> migrate -> contract).
* Hybrid/on-prem: every external dependency is configured by URL/credentials (S3 API, OIDC issuer, AMQP, SMTP, payment provider),
  so the same images run on-prem (SeaweedFS, self-hosted Keycloak) or in cloud (managed PostgreSQL, S3, managed RabbitMQ).

## Backup and disaster recovery

| Asset | Backup | Restore test |
|---|---|---|
| PostgreSQL | Continuous WAL archiving + daily base backups (e.g. CloudNativePG/pgBackRest/managed PITR), 35-day retention, cross-region copy | Monthly: restore to a scratch cluster, run `flyway validate` and smoke tests, record RTO |
| Object storage | Bucket versioning + replication to a second site/region; originals are the source for re-transcoding | Quarterly: restore a sample and re-run processing |
| Keycloak | Realm export + its PostgreSQL backups | With DB drill |
| RabbitMQ | Quorum queues replicate; messages are reconstructible (jobs re-queued from `video_processing_jobs`) | Chaos test: kill broker node |
| Configuration | Git (Helm values, OpenTofu) | n/a |

## Runbooks (abridged)

| Symptom | Actions |
|---|---|
| Transcoding backlog alert | Check worker pod count/CPU; scale `worker` (or KEDA max); inspect `lms_worker_jobs_total{result="error"}`; check storage latency |
| Messages in DLQ | Inspect payload in RabbitMQ UI; fix cause; re-drive by setting job `RETRY_SCHEDULED` or `POST /studio/media/{id}/retry` |
| Payments captured but access missing | Query `event_publication` for incomplete `PaymentCaptured` publications; resubmit (restart or Modulith resubmission); verify order status |
| Webhook signature rejections | Verify `RAZORPAY_WEBHOOK_SECRET` rotation; check source IPs; provider dashboard |
| Payout failures | `GET /api/v1/admin/payouts?status=FAILED`; failed payouts are reversed automatically; contact instructor to fix account |
| Elevated 5xx | Correlate by `correlationId` in logs/traces; check DB pool saturation (`hikaricp_connections_pending`), Valkey, OpenSearch |

## Validation plan (before go-live)

1. Load: k6/Gatling scenarios for browse, enroll, playback grant + segment fetch, progress heartbeats, checkout.
2. Spike: 10x traffic for 5 minutes on catalog and playback endpoints.
3. Soak: 8 hours at expected peak; watch heap, DB connections, outbox backlog.
4. Resilience: kill API pods, a worker mid-transcode, a broker node, Valkey; verify no lost payments/progress.
5. Media: interrupted/resumed uploads, corrupt files, very long/very large files, duplicate result delivery.
6. Payments: duplicate webhooks, out-of-order events, lost callbacks (reconciliation), partial refunds.
7. Security: OWASP ZAP baseline against staging, authenticated scans of studio/admin, penetration test.
8. Restore drill and DR failover rehearsal; replace the assumptions above with measured values.
