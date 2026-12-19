# Security, privacy and compliance

## Controls implemented

| Area | Control | Where |
|---|---|---|
| Identity | Keycloak OIDC; Authorization Code + PKCE for web and mobile (system browser); no passwords in the platform | `infra/keycloak/lms-realm.json`, `web/src/lib/auth.tsx`, `mobile/src/auth.tsx` |
| Tokens | RS256 JWT validation (issuer, audience `lms-api`, expiry), 5-minute access tokens, rotating refresh tokens; web stores tokens in sessionStorage, mobile in Keychain/Keystore | `SecurityConfig`, realm config |
| MFA | TOTP policy in realm; `ADMIN_MFA_REQUIRED=true` rejects admin API calls without an MFA `amr`/`acr` claim | `MfaEnforcementFilter` |
| Least privilege | Roles + permissions in DB, `@PreAuthorize` on every admin/studio endpoint, ownership and entitlement checks in services; 404 instead of 403 for others' resources | all modules |
| Account lifecycle | Suspension blocks all API access within 60 s (cache TTL); self-service erasure anonymises PII | `identity` |
| Input validation | Bean Validation on every request DTO, whitelisted sort fields, bounded page sizes, length limits; JSON-only API | controllers |
| Injection | JPA/parameterised SQL only; search text bound as parameters (LIKE wildcards escaped) | repositories, `PostgresCourseSearch` |
| XSS/CSRF | React escaping, no `dangerouslySetInnerHTML` except JSON-LD (escaped `<`), strict CSP, `frame-ancestors 'none'`; API is stateless bearer-token so CSRF tokens are not applicable | `web/next.config.ts`, `SecurityConfig` |
| CORS | Explicit origin allow-list; no credentials | `lms.security.cors-allowed-origins` |
| Transport | HSTS, TLS at ingress; internal mTLS via service mesh optional | Helm ingress |
| Rate limiting & abuse | Per-user/IP fixed-window limits (Valkey-backed), stricter on checkout/refunds/reports; edge limits in NGINX/ingress; Keycloak brute-force protection | `RateLimitFilter`, `nginx.conf`, realm |
| Uploads | Allow-listed MIME + extension, size limits, quotas, server-side magic-byte check after upload, ClamAV scan, ffprobe validation, filename sanitisation, uploads go straight to private storage via presigned URLs | `MediaService`, `FileSignatures`, worker |
| Untrusted media isolation | Worker is a separate deployment, non-root, read-only root FS, dropped capabilities, egress NetworkPolicy, FFmpeg `-protocol_whitelist file`, time limits | worker, Helm |
| Playback | Entitlement check -> HMAC-signed, user- and asset-bound, expiring token; playlist rewriting; originals never exposed. (Not DRM: screen recording cannot be prevented; evaluate Widevine/FairPlay + forensic watermarking if required.) | `PlaybackTokens`, `MediaDeliveryController` |
| Payments | Hosted/tokenised collection only - no card data touches the platform (reduces PCI DSS scope to SAQ-A); client confirmation and webhooks verified with HMAC-SHA256 and constant-time comparison; webhook de-duplication; amounts validated server-side; reconciliation jobs | `payment` |
| Payouts | Bank/UPI details tokenised at the payout provider; only masked references stored | `instructor`, `revenue` |
| Secrets | Never in source; env/secret store (Kubernetes Secrets via External Secrets, Vault, cloud KMS). Startup fails if the playback signing key is short; sandbox payments are refused with the `prod` profile | config classes |
| Audit | Security/finance actions recorded atomically with the change (actor, IP, correlation id) | `governance` |
| Supply chain | SBOMs (CycloneDX for Maven, BuildKit SBOM/provenance for images), Trivy fs/image scans, gitleaks, dependency review with licence policy, Dependabot | CI |

## Threat model highlights (STRIDE)

| Threat | Mitigation |
|---|---|
| Stolen access token | Short TTL, audience restriction, refresh rotation, account suspension, rate limits |
| Paying once, accessing twice / forged webhook | Signature verification, webhook de-dup, idempotent fulfilment, provider reconciliation |
| Coupon abuse / race | Atomic conditional redemption counter, per-user limits, audit |
| Instructor uploads malware / decompression bombs | Signature + ClamAV + ffprobe limits, sandboxed worker, timeouts, quotas |
| Link sharing of paid videos | Short-lived user-bound tokens; tokens contain the user id for forensics; optional DRM/watermarking |
| Revenue-share inflation via fake watch time | Heartbeat cap (60 s), server time sanity checks, entitled users only; anomaly detection on watch telemetry recommended |
| Insider misuse | Fine-grained permissions, MFA for admins, immutable audit log, payouts require `payout:manage` |
| Data exfiltration from storage | Private bucket, no public ACLs, presigned URLs with short TTL, encryption at rest (enable SSE / volume encryption) |

## Privacy and compliance (India)

Requires review by qualified legal and accounting advisers before launch:

* **DPDP Act 2023**: privacy notice (`/legal/privacy` template), consent capture for marketing (`marketing_consent` with timestamp),
  erasure (`DELETE /api/v1/me`), grievance officer, data-retention schedule (see `docs/data-model.md`), breach notification runbook.
* **GST**: prices are GST-inclusive; tax component stored per order line. Invoice numbering/format, B2B GSTIN capture and
  e-invoicing thresholds must be confirmed. Instructor GSTIN captured for marketplace TCS/TDS evaluation.
* **Consumer Protection (E-Commerce) Rules**: refund policy disclosure (`/legal/terms`), grievance redressal, seller (instructor) details.
* **RBI / payment rules**: tokenised collection via the payment aggregator; recurring mandates (e-mandate AFA) need provider support before enabling auto-renewal.
* **KYC for payouts**: provider-side KYC/penny-drop for instructor accounts; PAN collection only via the provider.
* **App stores**: in-app sale of digital content on iOS/Android may be subject to store billing rules; the mobile app hands purchases to web checkout - confirm this per current store policies and region.
