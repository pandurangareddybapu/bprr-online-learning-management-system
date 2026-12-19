# Open-source licence matrix

Open source does not mean every edition, plugin or hosted service is free of restrictions. The SBOM (`backend/target/classes/META-INF/sbom/application.cdx.json`,
container SBOMs from CI) is the authoritative inventory of direct and transitive dependencies; this table covers the major components.
**Have qualified counsel confirm obligations before production use.**

| Component | Licence | Category | Notes / obligations |
|---|---|---|---|
| OpenJDK (Eclipse Temurin 25) | GPLv2 + Classpath Exception | Copyleft with linking exception | Safe to run/ship applications; keep notices |
| Spring Boot / Framework / Security / Data / AMQP / Modulith | Apache-2.0 | Permissive | Notices |
| Hibernate ORM / Validator | Apache-2.0 (Hibernate 7) | Permissive | |
| Flyway (Community) | Apache-2.0 | Mixed-licence product | Some database support/features are only in commercial editions; PostgreSQL support used here is in the OSS module |
| PostgreSQL / pgJDBC | PostgreSQL Licence / BSD-2 | Permissive | |
| Jackson, Micrometer, OpenTelemetry, springdoc, AWS SDK v2 | Apache-2.0 | Permissive | |
| RabbitMQ | MPL-2.0 | Weak copyleft (file-level) | Unmodified use is fine; modifications to MPL files must be shared |
| Valkey | BSD-3-Clause | Permissive | Used instead of Redis: Redis 7.4+ moved to RSALv2/SSPL, and Redis 8 added AGPLv3 as an option - review before switching |
| OpenSearch | Apache-2.0 | Permissive | |
| Keycloak | Apache-2.0 | Permissive | |
| SeaweedFS | Apache-2.0 | Permissive | Enterprise features are separate |
| FFmpeg | LGPL-2.1+ or GPL-2+ depending on build | Copyleft | The Ubuntu `ffmpeg` package used in the worker image is built with GPL components (e.g. libx264). Running it as a separate process does not link it into our code, but **distributing the image distributes GPL binaries**: provide source/offer and notices, or build an LGPL-only FFmpeg and use a non-GPL encoder. Document the exact build flags used in production. |
| x264 | GPL-2+ | Copyleft | Commercial licence available from x264 LLC if GPL obligations are not acceptable |
| ClamAV | GPL-2.0 | Copyleft | Separate process/container; no linking |
| Next.js, React, React Native, Expo, TanStack, Zustand, Zod, React Hook Form, Tailwind, lucide | MIT (lucide: ISC) | Permissive | |
| Shaka Player | Apache-2.0 | Permissive | |
| oidc-client-ts | Apache-2.0 | Permissive | |
| NGINX (OSS) | BSD-2-Clause | Permissive | NGINX Plus is commercial |
| Prometheus, Grafana OSS, Loki, OpenTelemetry Collector | Apache-2.0 / AGPL-3.0 (Grafana, Loki) | Mixed | Grafana/Loki are AGPLv3: fine for internal operation; modifications offered over a network trigger source obligations |
| Helm / OpenTofu | Apache-2.0 / MPL-2.0 | Permissive / weak copyleft | OpenTofu chosen over Terraform (BSL 1.1, source-available) |
| Lago (evaluated, not used) | AGPL-3.0 | Copyleft | Network-use clause; custom ledger implemented instead |
| Kill Bill (evaluated, not used) | Apache-2.0 | Permissive | Candidate if billing complexity grows |
| Razorpay, Expo Push, SMTP relay, CDN | Commercial services | Not open source | Governed by service terms and DPAs |

CI blocks newly added dependencies licensed AGPL/SSPL on pull requests (`dependency-review-action`); approved exceptions must be documented here.
