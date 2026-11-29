# ReelDesk — OTT content management & streaming catalog

A full-stack CMS for a video-streaming (OTT) platform: editors build titles and episodes in an admin dashboard,
publish them to a public catalog, and signed-in viewers stream them over **HLS** with expiring, HMAC-signed
manifest URLs.

**Stack:** Java 21 · Spring Boot 3.5 · Spring Security + JWT · Spring Data JPA / Hibernate · MySQL 8 · Flyway ·
Angular 22 (standalone components, signals, RxJS) · TypeScript · Bootstrap 5 · hls.js · JUnit 5 · Mockito · MockMvc ·
Vitest · Docker Compose · GitHub Actions

```
 Angular SPA (nginx) ──/api──▶ Spring Boot REST API ──JPA/Hibernate──▶ MySQL (Flyway migrations)
   │  JWT interceptor            │  JWT filter, role rules
   │  hls.js player ◀──signed manifest URL (HMAC, expiry)── CDN origin
```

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

## Tests

| Layer | What is covered |
|---|---|
| `JwtServiceTest` | round-trip claims, expired token, wrong key, short secret fails fast |
| `UrlSignerTest` | valid signature, tampered path/expiry, expired link |
| `TitleServiceTest` (Mockito) | unique slugs, publish rules, optimistic-lock conflict, duplicate episode, drafts hidden |
| `ApiIntegrationTest` (MockMvc + H2 in MySQL mode + Flyway) | 401 vs 403 by role, validation errors, full create → episode → publish → search → signed playback flow, stale update → 409, admin-only delete |
| Angular (Vitest) | interceptor + auth service, login flow and redirects, error formatting, app shell |

```bash
cd backend && mvn verify          # JUnit + Mockito + MockMvc, JaCoCo report in target/site/jacoco
cd frontend && npm test -- --watch=false
```

CI (GitHub Actions) runs both on every push.

## Run it

**Everything in Docker:**
```bash
docker compose up --build
# web:     http://localhost:8081   (admin@reeldesk.local / admin12345)
# api:     http://localhost:8080/swagger-ui.html
```
`SEED_DEMO=true` loads a small demo catalog that streams a public HLS test stream.

**Local dev:**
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

## API at a glance

| Method | Path | Access |
|---|---|---|
| POST | `/api/auth/register`, `/api/auth/login` | public |
| GET | `/api/public/titles?q=&category=&page=` · `/api/public/titles/{slug}` · `/api/public/categories` | public |
| GET | `/api/me` | signed in |
| GET | `/api/playback/episodes/{id}` | signed in |
| GET/POST/PUT | `/api/admin/titles[/{id}]`, `/api/admin/titles/{id}/publish`, `/unpublish`, `/episodes` | ADMIN, EDITOR |
| GET | `/api/admin/dashboard` | ADMIN, EDITOR |
| DELETE | `/api/admin/titles/{id}`, `/api/admin/episodes/{id}` | ADMIN |
