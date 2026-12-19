# API contract

The machine-readable contract is the OpenAPI 3 document served by the platform API at `/v3/api-docs` (Swagger UI at
`/swagger-ui.html`; disable both in production with `springdoc.api-docs.enabled=false` or restrict them at the edge).
The typed TypeScript client used by web and mobile is in `packages/api-client`.

## Conventions

| Concern | Rule |
|---|---|
| Versioning | URI prefix `/api/v1`. Breaking changes ship as `/api/v2` alongside v1 for a deprecation window. Message contracts to the worker carry `schemaVersion`. |
| Auth | `Authorization: Bearer <access token>` from Keycloak (audience `lms-api`). Public catalog GETs work anonymously. |
| Authorization | Role (`LEARNER`, `INSTRUCTOR`, `ADMIN`) + fine-grained permissions (`course:moderate`, `refund:approve`, `payout:manage`, ...). Resource checks in services: instructor owns course; learner holds an entitlement; admin has the permission. Admin APIs can require MFA (`ADMIN_MFA_REQUIRED=true`). |
| Errors | RFC 9457 `application/problem+json` with a stable `code`, optional field `errors`, and `correlationId`. 400 validation, 401 unauthenticated, 403 forbidden/`mfa_required`, 404 (also used to avoid leaking existence), 409 conflict/`concurrent_modification`, 422 business rule, 429 rate limited. |
| Pagination | `page` (0-based), `size` (max 100), whitelisted `sort`. Response: `{items, page, size, totalItems, totalPages}`. |
| Idempotency | `Idempotency-Key` header required on `POST /checkout`; also used by payout runs. Same key returns the same order. Webhooks are de-duplicated by provider event id. |
| Correlation | Send/receive `X-Correlation-Id`; it is logged, traced and returned in problems. |
| Rate limits | Per user (or IP when anonymous), stricter for checkout/refund/report endpoints. `RateLimit-Limit`, `RateLimit-Remaining`, `Retry-After`. |
| Money | Integer minor units (paise) + ISO currency. Prices are GST-inclusive; responses expose the tax component. |
| Time | ISO-8601 UTC instants. |

## Endpoint catalogue

### Identity & instructors
| Method | Path | Purpose |
|---|---|---|
| GET/PATCH/DELETE | `/api/v1/me` | Profile, consent, self-service erasure |
| POST | `/api/v1/instructor/apply` | Apply to teach |
| GET/PUT | `/api/v1/instructor/me` | Instructor profile |
| PUT | `/api/v1/instructor/me/payout-account` | Tokenise UPI/bank payout destination |
| GET | `/api/v1/instructors/{id}`, `/api/v1/instructors/{id}/courses` | Public profile, courses |
| GET/POST | `/api/v1/admin/users`, `/{id}/suspend`, `/{id}/reinstate`, `/{id}/roles` | User administration |
| GET/POST | `/api/v1/admin/instructors`, `/{id}/approve`, `/{id}/reject`, `/{id}/suspend` | Onboarding workflow |

### Catalog & authoring
| Method | Path | Purpose |
|---|---|---|
| GET | `/api/v1/categories`, `/api/v1/courses?q&category&level&language&free&minRating&subscription&sort&page&size` | Discovery |
| GET | `/api/v1/courses/{slug}`, `/api/v1/courses/{slug}/related` | Course detail, recommendations |
| GET | `/api/v1/courses/{courseId}/preview/{lessonId}` | Free-preview playback grant |
| CRUD | `/api/v1/studio/courses[/{id}]`, `/sections`, `/lessons`, `.../order` | Authoring and ordering |
| GET/POST | `/api/v1/studio/courses/{id}/readiness`, `/submit`, `/unpublish`, `/reopen`, `/versions` | Publishing workflow |
| GET/POST | `/api/v1/admin/courses`, `/{id}/approve`, `/{id}/reject`, `/{id}/unpublish` | Moderation |
| POST | `/api/v1/admin/categories`, `/api/v1/admin/search/reindex` | Catalog administration |

### Media
| Method | Path | Purpose |
|---|---|---|
| POST | `/api/v1/studio/courses/{id}/uploads` | Create resumable upload session (ownership, type, size, quota checks) |
| GET | `/api/v1/studio/uploads/{sessionId}` | Uploaded parts (resume) |
| POST | `/api/v1/studio/uploads/{sessionId}/parts` | Presigned part URLs |
| POST/DELETE | `/api/v1/studio/uploads/{sessionId}/complete`, `/api/v1/studio/uploads/{sessionId}` | Complete (validate + enqueue) / abort |
| GET/POST | `/api/v1/studio/media/{assetId}`, `/retry`, `/preview`, `/subtitles` | Processing status, retry, instructor preview, captions |
| GET | `/media/hls/{assetId}/{path}?token=` | Token-gated HLS delivery (playlists rewritten) |
| GET | `/media/public/{assetId}` | Public images / posters (redirect to short-lived URL) |
| GET | `/api/v1/admin/media/jobs?status=` | Processing job operations view |

### Learning, assessment, engagement
| Method | Path | Purpose |
|---|---|---|
| POST | `/api/v1/enrollments` | Enroll (free / subscription) |
| GET | `/api/v1/me/enrollments[/{courseId}]` | My courses |
| GET | `/api/v1/learn/courses/{courseId}` | Player data (locks, progress, resume point) |
| GET | `/api/v1/learn/lessons/{lessonId}` | Lesson content + signed playback grant |
| GET | `/api/v1/learn/lessons/{lessonId}/resources/{assetId}` | Short-lived download URL |
| PUT | `/api/v1/learn/lessons/{lessonId}/progress` | Resume position + completion |
| POST | `/api/v1/learn/watch-events` | Batched viewing telemetry (capped per heartbeat) |
| CRUD | `/api/v1/learn/bookmarks`, `/api/v1/learn/courses/{id}/bookmarks` | Bookmarks |
| GET/POST | `/api/v1/learn/courses/{id}/assessments`, `/api/v1/learn/assessments/{id}[/submissions]` | Take quizzes |
| CRUD | `/api/v1/studio/courses/{id}/assessments`, `/api/v1/studio/assessments/{id}/questions`, `/publish`, `/submissions`, `/api/v1/studio/submissions/{id}/grade` | Assessment authoring/grading |
| GET | `/api/v1/me/certificates`, `/api/v1/certificates/verify/{serial}` | Certificates, public verification |
| GET/PUT | `/api/v1/courses/{id}/reviews`, `/api/v1/courses/{id}/reviews/mine` | Reviews |
| POST | `/api/v1/studio/reviews/{id}/reply`, `/api/v1/admin/reviews/{id}/visibility` | Replies, moderation |
| GET/POST | `/api/v1/learn/courses/{id}/announcements`, `/api/v1/studio/courses/{id}/announcements` | Announcements |
| GET | `/api/v1/learning-paths[/{slug}]` (+ admin CRUD) | Learning paths |

### Commerce, payments, subscriptions, revenue
| Method | Path | Purpose |
|---|---|---|
| GET/POST/DELETE | `/api/v1/cart`, `/api/v1/cart/items[/{ref}]` | Cart |
| GET | `/api/v1/pricing/quote?courseIds&couponCode` | Price quote |
| POST | `/api/v1/checkout` (Idempotency-Key) | Create order + provider payment |
| GET | `/api/v1/me/orders[/{id}]` | Orders and receipts |
| POST | `/api/v1/me/orders/{id}/refunds` | Request refund |
| GET/POST | `/api/v1/payments/{id}`, `/api/v1/payments/{id}/confirm` | Payment status, signed client confirmation |
| POST | `/api/v1/payments/webhooks/{provider}` | Provider webhooks (signature verified) |
| POST | `/api/v1/payments/sandbox/{id}/simulate` | Sandbox provider only |
| GET | `/api/v1/bundles[/{slug}]` (+ admin CRUD) | Bundles |
| CRUD | `/api/v1/studio/coupons`, `/api/v1/admin/coupons`, `/api/v1/admin/promotions` | Coupons, promotions |
| GET/POST | `/api/v1/admin/orders`, `/api/v1/admin/refunds`, `/api/v1/admin/refunds/{id}/decision` | Finance operations |
| GET | `/api/v1/subscription-plans` | Plans |
| GET/POST | `/api/v1/subscriptions`, `/api/v1/subscriptions/me[/renew|/change-plan|/cancel|/resume]` | Subscription lifecycle |
| GET | `/api/v1/studio/earnings`, `/earnings/ledger`, `/payouts`, `/analytics` | Instructor finance & analytics |
| CRUD | `/api/v1/admin/commission-rules`, `/api/v1/admin/payouts[/run]`, `/api/v1/admin/revenue/subscription-share`, `/api/v1/admin/ledger/adjustments` | Revenue administration |

### Notifications, governance, analytics
| Method | Path | Purpose |
|---|---|---|
| GET/POST | `/api/v1/me/notifications[/unread-count|/{id}/read|/read-all]`, `/api/v1/me/notification-preferences`, `/api/v1/me/devices` | Notifications, preferences, push tokens |
| POST | `/api/v1/reports` | Report content |
| GET/POST | `/api/v1/admin/moderation-cases[/{id}/resolve]`, `/api/v1/admin/audit-logs` | Moderation, audit |
| GET | `/api/v1/admin/analytics/overview`, `/api/v1/admin/analytics/daily` | Platform KPIs, MRR |

## Example

```http
POST /api/v1/checkout
Authorization: Bearer eyJ...
Idempotency-Key: 6f1c2a2e-...
Content-Type: application/json

{"courseIds":["01a28b9e-..."],"couponCode":"LAUNCH20"}
```

```json
{
  "order": {"id":"01a2...","orderNumber":"ORD-20261219-K7QF2M","status":"PENDING_PAYMENT","subtotalMinor":49900,
            "discountMinor":9980,"taxMinor":6090,"totalMinor":39920,"currency":"INR","items":[...],"refunds":[]},
  "payment": {"paymentId":"01a2...","provider":"razorpay","providerOrderId":"order_P...","publicKey":"rzp_live_...","amountMinor":39920,"currency":"INR"}
}
```

```json
{"type":"https://docs.lms.local/errors/already_owned","title":"Unprocessable Content","status":422,
 "detail":"You already have access to 'Modern Java 25 for Backend Engineers'","code":"already_owned","correlationId":"9f1d..."}
```
