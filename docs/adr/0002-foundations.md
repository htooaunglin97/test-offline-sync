# ADR-0002: Repository foundations and local development topology

- **Status**: Accepted — M1 completed 2026-12-22.
- **Related**: ADR-0001; `docs/ARCHITECTURE.md` §5, §12, §16, §17; `README.md`.

## Context

M1 establishes the production repository skeleton before feature work: a Spring Boot backend, an Angular frontend, a local development environment, and CI. The setup must make everyday work fast, keep the browser on the same origin as the API (so cookies and CSRF behave like production), and keep tests repeatable without hiding database or browser semantics. It also has to work with the baseline verified in M0: Java 25, Spring Boot 4.2.1, PostgreSQL 18.7, Angular 22.3.x, Node 24.19.0.

## Decision

### 1. Local development topology

- **Compose runs the database only.** `infra/compose/compose.yaml` defines a single `db` service using the pinned PostgreSQL 18.7 digest from ADR-0001. The database name, user, and password default to `fieldsync` (local development credentials only) and are overridable from the environment. The host port defaults to **5433** so it does not collide with a locally installed PostgreSQL. The data volume is mounted at `/var/lib/postgresql` (PostgreSQL 18 layout). A `pg_isready` healthcheck guards startup.
- **Backend and frontend run locally.** The backend starts on port 8080 via the Maven Wrapper; the Angular dev server starts on port 4200 and proxies `/api` to `http://localhost:8080` (`frontend/proxy.conf.json`). The browser therefore sees one origin in development, matching the planned same-origin production topology.
- **One command starts the stack.** `make dev` runs `scripts/dev.sh`, which starts the database container, resolves JDK 25 via `scripts/java-env.sh`, loads `.env` if present, starts the backend and frontend in parallel, and stops both child processes on exit. The database container remains running until `make db-down`.
- **Configuration is environment-driven.** `.env.example` documents `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `DB_PORT`, `DB_URL`, and `SERVER_PORT`. `.env` is git-ignored.
- **Why not run everything in Compose yet?** Local Maven and `ng serve` give faster restarts and hot reload while features are being built. The full-stack Compose profile with nginx, built Angular assets, and the chaos tools is added when E2E and PWA tests need it (M8–M9).

### 2. Backend foundations

- **Package structure**: `com.fieldsync` with `common.config`, `common.web`, and `common.error`; feature modules (`auth`, `workspace`, `workitem`, `project`, `sync`) are added in later milestones.
- **Configuration** (`backend/src/main/resources/application.yml`):
  - Datasource defaults to `jdbc:postgresql://localhost:5433/fieldsync`, overridable with `DB_URL`, `DB_USER`, `DB_PASSWORD`.
  - `spring.jpa.hibernate.ddl-auto=validate` and `spring.jpa.open-in-view=false` from the start; Flyway owns the schema.
  - Hibernate JDBC time zone set to UTC.
  - Server port `${SERVER_PORT:8080}`, graceful shutdown.
  - Actuator exposes only `health` and `info`; health details are not shown publicly; `info.app.*` metadata is exposed via `management.info.env.enabled`.
- **`Clock` bean** (`TimeConfig`, UTC) is injected wherever time is needed, so timestamps and later token/retry behaviour can be tested deterministically.
- **Service identity endpoint**: `GET /api/v1/ping` returns `{ status, service, time }`.
- **RFC 9457 error handling** (`ApiExceptionHandler`):
  - `ApiException` carries a stable `ErrorCode` (status + title) and a safe detail message.
  - Validation failures return `400 VALIDATION_FAILED` with an `errors` array of `{ field, message }`.
  - Framework MVC errors (unknown route 404, wrong method 405, unsupported media type 415, etc.) are rendered as `application/problem+json` with a mapped `code`.
  - Unexpected exceptions are logged with their stack trace and returned as `500 INTERNAL_ERROR` with a generic detail; internal messages are never exposed.
  - Every problem response includes `code`, `timestamp` (from the injected clock), and `instance`.
- **Schema baseline**: `V1__baseline.sql` creates the `users` table from the architecture schema (UUID primary key, normalised email with a unique `lower(email)` index, password hash, display name, status check, timestamps). Authentication code and further tables arrive in M2+.
- **Tests**: Testcontainers with the same PostgreSQL image and digest as Compose (`@ServiceConnection`); full-context MockMvc tests cover context startup, Flyway baseline, ping, actuator health/info, 404/405 problem details, custom `ApiException`, validation errors, and that unexpected errors do not leak messages.

### 3. Frontend foundations

- **Angular 22.3 workspace** generated from the CLI: standalone bootstrap, zoneless change detection (no `zone.js`), strict TypeScript, CSS, routing enabled, Vitest test builder, no SSR. The generated root component is replaced by a product shell.
- **Shell**: `App` renders a skip link, header with the FieldSync brand, a `<main id="main-content">` landmark, `<router-outlet>`, and a footer. `styles.css` defines design tokens (colour, typography scale, spacing, radii, shadows, content width) with light and dark values via `prefers-color-scheme`, a reset, visible focus styles, and reduced-motion handling.
- **Routing**: lazy-loaded standalone pages for `/` (overview) and `**` (not found), each with a route title. `app.config.ts` provides the router with in-memory scroll restoration and browser global error listeners.
- **No UI framework** is added. Components use scoped CSS and the shared tokens; the 404 page is the first error state and reuses the token-based styling.
- **Dev proxy**: `proxy.conf.json` forwards `/api` to `localhost:8080`; the serve target references it.
- **Budgets**: production initial bundle warns at 300 kB and errors at 500 kB; component styles warn at 4 kB and error at 8 kB.
- **Tests**: Vitest + TestBed tests cover the shell landmarks/skip link, home page content, not-found page and back link, and lazy route rendering with `RouterTestingHarness` (6 tests).

### 4. Continuous integration

`.github/workflows/ci.yml` runs on pushes to `main` and on all pull requests, with concurrency cancellation per ref:

- **backend**: Temurin 25, Maven cache, `./mvnw -B verify` from `backend/` (Testcontainers uses the runner's Docker daemon).
- **frontend**: Node version from `frontend/.nvmrc` (24.19.0), npm cache, `npm ci`, unit tests with `--watch=false`, production build enforcing budgets.

One-command E2E, API-contract, and dependency-audit jobs are added when those suites exist.

### 5. Compatibility spikes

The M0 spikes remain under `spikes/` as documented evidence and are not built by the application tooling or CI. They can be removed once the application has equivalent coverage; ADR-0001 retains the results.

## Consequences

- **Verified result**: backend `./mvnw -B verify` passes **9 tests** (Testcontainers PostgreSQL 18.7); frontend Vitest passes **6 tests**; the production build's initial bundle is **216.49 kB raw / 60.99 kB estimated transfer** (within budgets). `scripts/dev.sh` was verified end-to-end: `/api/v1/ping` through the Angular proxy and `/actuator/health` direct both return successfully, and the script stops backend and frontend on exit.
- **First-run costs**: the first `spring-boot:run` and `npm ci` download dependencies (slow on a constrained network); later runs use caches. JDK 25 is auto-detected on macOS via `/usr/libexec/java_home -v 25`; other systems must set `JAVA_HOME`.
- **Database lifecycle**: `make db-down` stops the container but keeps the named volume; `docker compose -f infra/compose/compose.yaml down -v` removes local data. Flyway runs at backend startup on every environment.
- **Error contract is now fixed for future endpoints**: new failures should extend `ErrorCode` and be raised as `ApiException` rather than returning ad-hoc error bodies.
- **Health detail defaults to hidden**; developers can inspect database health through logs or direct queries. A local profile can temporarily enable details if needed without changing the default.
- **Deferred**: authentication, domain endpoints, IndexedDB, the service worker, the full-stack nginx profile, and the chaos lab each have a dedicated later milestone.
