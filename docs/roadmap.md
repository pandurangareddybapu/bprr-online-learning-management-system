# Delivery status and roadmap

Status of the phases defined in the architecture document. "Done" means implemented with automated tests in this repository;
items marked "next" are deliberate follow-ups.

| Phase | Scope | Status | Evidence / remaining work |
|---|---|---|---|
| 1. Foundation | Java 25 toolchain, Spring Boot baseline, CI, identity, roles, instructors | Done | Enforcer + Temurin 25 build; `SmokeIT`, `ModularityTest`; Keycloak realm; CI workflow |
| 2. Course authoring | Courses, curriculum, lessons, assets, moderation, publishing, versioning | Done | `MarketplaceFlowIT` (create -> submit -> approve -> searchable) |
| 3. Video pipeline | Resumable uploads, workers, storage, HLS playback | Done | `JobProcessorTest` (real FFmpeg), upload/complete/playback in `MarketplaceFlowIT`. Next: KEDA queue-based autoscaling, CMAF/fMP4 + HEVC/AV1 ladders, per-title encoding |
| 4. Learning experience | Catalog, search, enrollment, progress, dashboard | Done | Postgres FTS + OpenSearch adapter; player, bookmarks, resume |
| 5. Commerce | Orders, payments, commissions, refunds, subscriptions | Done | Idempotent checkout, signed confirm, webhooks, ledger, refunds, subscriptions. Next: provider-side recurring mandates for auto-renew, GST invoice PDFs, bundle-level coupons |
| 6. Learning outcomes | Assessments, certificates, notifications | Done | Auto-graded quizzes, manual grading, certificate issuance + public verification, email/in-app/push |
| 7. Administration | Moderation, analytics, finance, reporting | Done | Admin console; audit log; KPIs incl. MRR. Next: ClickHouse analytics, exports |
| 8. Mobile | Android & iOS learner/instructor experiences | Done (core) | Expo app: PKCE auth, catalog, enroll, HLS playback with progress, instructor companion. Next: offline downloads (requires DRM decision), EAS build profiles, device-farm tests |
| 9. Production readiness | Security, load, DR, monitoring, rollout | Partially done | Hardening, observability, Helm/OpenTofu, alerts, runbooks are in place. **Required before launch**: load/soak/spike results, pen test, restore drill, legal review (DPDP, GST, consumer rules), real provider credentials |

## Known limitations

* DRM (Widevine/FairPlay) and forensic watermarking are not implemented; signed tokens do not stop screen recording.
* Live streaming (SRS/MediaMTX) is out of scope for this release.
* Subscription renewals are prepaid (learner-initiated with reminders and grace period); automatic recurring charges need
  RBI e-mandate support from the provider.
* Corporate/B2B learning (seats, SSO per tenant) is a later extension; the identity model (realms/organisations in Keycloak) allows it.
* Temporal and Kafka are intentionally not deployed (see `docs/java25-compatibility.md`).
