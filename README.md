# ReelDesk — OTT content management & streaming platform

A full-stack platform for a video-streaming (OTT) service: editors build titles and episodes in an admin dashboard,
publish them to a public catalog, and signed-in viewers stream them over **HLS** with expiring, HMAC-signed
manifest URLs. Playback progress flows through **Kafka** into a separate **analytics microservice** (MongoDB),
which the API reads back over **gRPC** to build each viewer's "Continue watching" row.

**Stack:** Java 21 · Spring Boot 3.5 · Spring Security + JWT · JPA / Hibernate · MySQL 8 · Flyway ·
Apache Kafka · MongoDB · gRPC / Protocol Buffers · Resilience4j · Micrometer + Prometheus + Grafana ·
Angular 22 · hls.js · JUnit 5 · Mockito · Docker · Kubernetes (kustomize, kind) · GitHub Actions

```
                              ┌──────────────── Kubernetes namespace: reeldesk ────────────────┐
 browser ──▶ Ingress ──▶ web (nginx + Angular) ──/api──▶ api (Spring Boot, 2–10 pods, HPA)        │
                                                    │  │  JPA ──▶ MySQL (catalog, users)          │
              player heartbeat (POST /progress) ────┘  │                                          │
                                                       ├─ produce ──▶ Kafka  reeldesk.playback-events (6 partitions, key = userId)
                                                       │                 │                         │
                                                       │                 ▼ consume (+ retry, DLT)  │
                                                       │       analytics (Spring Boot, 2–6 pods) ──▶ MongoDB (watch_progress)
                                                       │                 ▲                         │
                                                       └─ gRPC (deadline, retry, circuit breaker) ─┘
                                Prometheus scrapes /actuator/prometheus on every pod ──▶ Grafana    │
                              └────────────────────────────────────────────────────────────────────┘
```

## Services

| Service | Owns | Talks to |
|---|---|---|
| `backend/` — catalog API | titles, episodes, users (MySQL); auth; signed playback URLs | produces to Kafka, calls analytics over gRPC |
| `analytics/` — watch-history microservice | watch progress (MongoDB) | consumes Kafka; serves gRPC `WatchHistory` |
| `frontend/` — Angular SPA | — | REST `/api/**` through nginx |
| `proto/` | the gRPC contract shared by both Java services | — |

## Features

**Backend (`/backend`)**
- REST API with three surfaces: `/api/public/**` (catalog, no auth), `/api/admin/**` (CMS, ADMIN/EDITOR), `/api/playback/**` (signed-in users).
- Stateless auth with **Spring Security + JWT** (HS256, issuer + expiry checks); BCrypt password hashing; role-based access
  (`DELETE` is admin-only); same error for unknown email and wrong password, so accounts cannot be enumerated.
- **JPA/Hibernate** domain: `Title` → `Episode` (one-to-many, orphan removal), `Category`, `AppUser`.
  `@EntityGraph` fetches categories with the page, avoiding N+1 queries on catalog listings.
- **Optimistic locking** (`@Version`): a stale edit from a second editor gets `409 Conflict` instead of silently overwriting.
- Publishing workflow with business rules (poster, category and at least one video required; movies have exactly one)
  returned as `422` with a list of violations.
- Search + category filter + pagination with JPA **Specifications** (LIKE input escaped).
- **Signed HLS playback URLs**: HMAC-SHA256 over path + expiry, constant-time verification; viewers get published titles only,
  staff can preview drafts.
- Schema owned by **Flyway** migrations (`V1` schema, `V2` indexes for the catalog and admin queries); Hibernate `ddl-auto: none`.
- One error shape everywhere: RFC 7807 `problem+json` via `@RestControllerAdvice` (validation field errors, 401/403/404/409/422).
- **Swagger / OpenAPI** UI at `/swagger-ui.html` with bearer-auth support; Actuator health check.

**Frontend (`/frontend`)**
- Public catalog with debounced search (`debounceTime` → `distinctUntilChanged` → `switchMap` cancels stale requests) and category filter.
- Title page with an **HLS player** (native on Safari, `hls.js` lazy-loaded as its own chunk elsewhere).
- Admin dashboard (stats) and CMS: title list with filters, create/edit form with reactive-form validation that mirrors the API,
  episode management, publish/unpublish with the API's rule violations shown inline.
- Functional **HTTP interceptor** adds the JWT to `/api` calls only (never to the CDN) and signs the user out on 401;
  route guards for staff pages; open-redirect-safe `?next=` handling.
- Lazy-loaded routes; signals for state; Bootstrap 5 responsive layout.


## Design notes and trade-offs

**Why Kafka between the player and analytics?** Progress heartbeats are high-volume, write-only and
tolerant of a few seconds of delay. Publishing them asynchronously keeps the API's request path to one
MySQL read and a non-blocking `send()`, and the analytics service can be down, redeployed or scaled
without losing events: they wait in the topic and are consumed when it is back (`auto-offset-reset: earliest`).

**Ordering and duplicates.** Events are keyed by user id, so one viewer's events always land on the same
partition, in order. Kafka still delivers at least once (and a client can retry), so the consumer is
idempotent: each document holds the event time of the last write, and the Mongo upsert only matches if the
incoming event is newer. A stale or replayed event turns into a duplicate-key error on `_id` and is counted
as `stale` instead of moving the position backwards. Covered by `WatchHistoryServiceTest` against real MongoDB.

**Poison messages.** Unparseable or invalid events are not retried; they go straight to
`reeldesk.playback-events.DLT` so one bad record never blocks its partition. Transient errors (e.g. Mongo
briefly unavailable) get exponential back-off for up to 5 s first. `PlaybackEventPipelineTest` sends a bad
record followed by a good one on the same partition and checks both outcomes on an embedded broker.

**Why gRPC for the read path?** The API needs a typed, low-latency call between two internal services.
The `.proto` file is the single contract (both services generate code from `proto/`), payloads are small
binary messages over persistent HTTP/2 connections, and Kubernetes can probe the standard `grpc.health.v1`
service directly. In the cluster the API resolves `dns:///analytics:9090` against a *headless* Service and
uses `round_robin`, because a normal ClusterIP would pin each long-lived HTTP/2 connection to one pod.

**What happens when analytics is slow or down?** Continue-watching is a nice-to-have, so it must never
break the home page. Each call has a 300 ms deadline and one retry; a Resilience4j circuit breaker opens
when 50% of the last 20 calls fail or are slow, after which the API stops calling for 10 s and immediately
returns an empty row with `"degraded": true`. The `reeldesk.analytics.fallbacks` metric and the
`AnalyticsCircuitOpen` alert make this visible. `GrpcWatchHistoryClientTest` checks retry, fallback and that
an open breaker makes no network call.

**Scaling.** API and analytics pods are stateless and scale with CPU-based HPAs. Analytics is capped at
6 replicas because the topic has 6 partitions; extra consumers in the group would sit idle. Rolling updates
use `maxUnavailable: 0`, PodDisruptionBudgets keep one pod up during node drains, and both Spring apps shut
down gracefully (the gRPC server reports NOT_SERVING, then drains in-flight calls).

**Known limits (dev setup).** Kafka, MySQL and MongoDB run as single-replica StatefulSets; production would
use replication factor 3 / replica sets or managed services. Secrets in `k8s/config.yaml` are dev values;
a real cluster would use External Secrets or Sealed Secrets. Kafka traffic is plaintext inside the cluster.

## Observability

- **Metrics:** both services expose `/actuator/prometheus` (HTTP latency histograms, JVM, Kafka client,
  Resilience4j, plus `reeldesk.playback.events{result}`, `reeldesk.analytics.fallbacks`,
  `analytics.events.processed{outcome}`). Prometheus discovers pods by annotation.
- **Dashboard:** `k8s/monitoring/reeldesk-overview.json` (request rate by status, p50/p95/p99 latency,
  events published vs processed, consumer lag, breaker state, heap) is provisioned into Grafana.
- **Alerts:** `k8s/monitoring/alerts.yml` — API 5xx rate, p95 latency, open circuit breaker, failed
  publishes, growing consumer lag.
- **Logs:** structured JSON (ECS format) via `LOGGING_STRUCTURED_FORMAT_CONSOLE=ecs`, ready for Loki/ELK.
- **Probes:** `/actuator/health/liveness` and `/readiness` on both services, plus a native gRPC readiness
  probe on analytics.

## Tests

| Layer | What is covered |
|---|---|
| `JwtServiceTest` | round-trip claims, expired token, wrong key, short secret fails fast |
| `UrlSignerTest` | valid signature, tampered path/expiry, expired link |
| `TitleServiceTest` (Mockito) | unique slugs, publish rules, optimistic-lock conflict, duplicate episode, drafts hidden |
| `ApiIntegrationTest` (MockMvc + H2 in MySQL mode + Flyway) | 401 vs 403 by role, validation errors, full create → episode → publish → search → signed playback flow, stale update → 409, admin-only delete |
| `WatchProgressServiceTest` (Mockito) | position clamped to episode length, drafts hidden from viewers, catalog join drops unpublished episodes, degraded path skips the DB |
| `GrpcWatchHistoryClientTest` (in-process gRPC) | response mapping, retry then graceful fallback, open circuit breaker makes no call |
| `WatchProgressApiTest` (MockMvc) | heartbeat → 202 + event, continue-watching joined with MySQL, validation/401/404, degraded → 200, probes and Prometheus endpoint |
| `WatchHistoryServiceTest` (real MongoDB) | newer event applied, out-of-order and replayed events ignored, finished episodes excluded, trending counts distinct viewers in window |
| `PlaybackEventPipelineTest` (embedded Kafka + MongoDB) | event → listener → Mongo; poison record → `.DLT` while the next record on the partition still lands |
| `WatchHistoryGrpcServiceTest` (in-process gRPC) | proto mapping, default limit, `INVALID_ARGUMENT` on bad input |
| Angular (Vitest) | interceptor + auth service, login flow and redirects, error formatting, app shell, progress/continue-watching HTTP calls |
| **End-to-end (kind)** | CI builds the three images, deploys `k8s/` to a kind cluster, then `scripts/e2e-smoke.sh` posts a heartbeat through nginx and waits for it to come back via Kafka → analytics → MongoDB → gRPC; finally checks Prometheus is scraping both services |

```bash
cd backend && mvn verify          # JUnit + Mockito + MockMvc + in-process gRPC
docker compose up -d mongo && (cd analytics && mvn verify)   # MongoDB + embedded Kafka
cd frontend && npm test -- --watch=false
```

CI (GitHub Actions) runs every suite, validates the Kubernetes manifests with kubeconform, and runs the
kind end-to-end test on every push.

## Run it

**Everything in Docker:**
```bash
docker compose up --build
# web:        http://localhost:8081   (admin@reeldesk.local / admin12345)
# api:        http://localhost:8080/swagger-ui.html
# grafana:    http://localhost:3000   (ReelDesk → service overview)
# prometheus: http://localhost:9091
# gRPC:       grpcurl -plaintext localhost:9090 list   (server reflection is on)
```

**On Kubernetes (kind):**
```bash
kind create cluster --name reeldesk
docker build -t reeldesk-api:local -f backend/Dockerfile .
docker build -t reeldesk-analytics:local -f analytics/Dockerfile .
docker build -t reeldesk-web:local frontend
for i in reeldesk-api reeldesk-analytics reeldesk-web; do kind load docker-image $i:local --name reeldesk; done
kubectl apply -k k8s
kubectl -n reeldesk port-forward svc/web 8081:80          # then open http://localhost:8081
BASE=http://localhost:8081 ./scripts/e2e-smoke.sh         # optional end-to-end check
```
`SEED_DEMO=true` loads a small demo catalog that streams a public HLS test stream.

**Local dev:** (the API runs standalone with `ANALYTICS_ENABLED=false`, the default)
```bash
docker compose up -d mysql
cd backend && ADMIN_EMAIL=admin@reeldesk.local ADMIN_PASSWORD=admin12345 SEED_DEMO=true mvn spring-boot:run
cd frontend && npm install && npm start      # http://localhost:4200, /api proxied to :8080
```

## Configuration

| Env var | Purpose |
|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | MySQL connection |
| `JWT_SECRET` | HS256 key, at least 32 bytes (startup fails otherwise) |
| `PLAYBACK_SIGNING_KEY`, `CDN_BASE_URL`, `PLAYBACK_TTL` | signed HLS manifest URLs |
| `ADMIN_EMAIL`, `ADMIN_PASSWORD` | first admin account, created on startup if missing |
| `CORS_ORIGINS` | allowed browser origins for local dev |
| `ANALYTICS_ENABLED` | `true` to publish to Kafka and call analytics; `false` runs the API standalone |
| `KAFKA_BOOTSTRAP_SERVERS`, `PLAYBACK_TOPIC` | Kafka connection and topic (both services) |
| `ANALYTICS_GRPC_TARGET`, `ANALYTICS_GRPC_DEADLINE` | analytics address (`dns:///analytics:9090`) and per-call deadline |
| `MONGODB_URI`, `GRPC_PORT` | analytics service: MongoDB connection and gRPC port |
| `LOGGING_STRUCTURED_FORMAT_CONSOLE` | `ecs` for JSON logs |

## API at a glance

| Method | Path | Access |
|---|---|---|
| POST | `/api/auth/register`, `/api/auth/login` | public |
| GET | `/api/public/titles?q=&category=&page=` · `/api/public/titles/{slug}` · `/api/public/categories` | public |
| GET | `/api/me` | signed in |
| GET | `/api/playback/episodes/{id}` | signed in |
| POST | `/api/playback/episodes/{id}/progress` (player heartbeat → Kafka, `202`) | signed in |
| GET | `/api/me/continue-watching?limit=` | signed in |
| GET/POST/PUT | `/api/admin/titles[/{id}]`, `/api/admin/titles/{id}/publish`, `/unpublish`, `/episodes` | ADMIN, EDITOR |
| GET | `/api/admin/dashboard` | ADMIN, EDITOR |
| DELETE | `/api/admin/titles/{id}`, `/api/admin/episodes/{id}` | ADMIN |

**gRPC (internal, analytics:9090):** `reeldesk.analytics.v1.WatchHistory/GetContinueWatching`,
`/GetTrending` — see `proto/reeldesk/analytics/v1/watch_history.proto`.
