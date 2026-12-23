# FieldSync

FieldSync is an **offline-first work item tracker**: an Angular single-page application backed by a Spring Boot service and PostgreSQL. Users can keep working when the network is unavailable — creating, editing, and deleting projects and work items on their device — and synchronize automatically when connectivity returns.

The design goes beyond response caching. The browser and the server hold independently changing replicas, and a small synchronization protocol reconciles them without losing acknowledged edits, duplicating operations, or silently overwriting concurrent changes.

> **Project status**
> M2 is complete: accounts, devices, refresh sessions, workspaces, memberships, audit events, and the Angular sign-in/register/workspace UI are implemented on top of the M1 foundation. Offline storage and synchronization are built in M3 onward. The `spikes/` directory contains throwaway verification projects, not the application implementation. See [Roadmap](#roadmap) and the ADRs in [`docs/adr/`](docs/adr/).

## Highlights

- **Accounts and workspaces**: Argon2id passwords, short-lived JWT access tokens, rotating refresh sessions in HttpOnly cookies, device registration/revocation, and owner/member workspace roles.
- **Offline CRUD** persisted in IndexedDB and durable across page refreshes, tab closes, and restarts.
- **Push/pull synchronization** with client-generated UUIDs, per-record server versions, and an idempotency ledger.
- **Field-level three-way merge** using server-side revision history. Genuine conflicts and delete/update races are resolved explicitly by a user.
- **Tombstones** for deletions and **cursor-based incremental pull** ordered by a commit-ordered, per-workspace sequence.
- **Durable outbox** with single-flight sync across tabs, exponential backoff with jitter, partial batch results, dependency handling, and crash recovery.
- **Security**: short-lived JWT access tokens, rotating refresh tokens in HttpOnly cookies, device registration and revocation, and workspace roles.
- **PWA app shell** that launches offline and never caches API data.

## Architecture at a glance

| Layer | Technology and responsibilities |
|---|---|
| Frontend | Angular 22 (standalone components, zoneless, signals + RxJS), typed Reactive Forms, custom IndexedDB wrapper and repositories, sync engine, Angular service worker for the app shell only |
| Backend | Java 25, Spring Boot 4.2.1 modular monolith: Spring MVC, Spring Data JPA / Hibernate 7.4, Spring Security, Bean Validation, Flyway, Actuator + Micrometer |
| Database | PostgreSQL 18.7: current-state tables, immutable `record_revisions` (JSONB), commit-ordered `change_log`, `sync_operations` ledger, conflicts, audit events |
| Verification | Vitest + Angular TestBed, Playwright (multi-device, multi-tab, offline, failure injection), Testcontainers PostgreSQL, Toxiproxy + a test-only fault-injection profile (from M9) |
| Tooling | Docker Compose, Maven Wrapper, npm lockfile, GitHub Actions |

A sync run is deliberately simple at the edges and strict in the middle:

```text
local write ──► IndexedDB transaction (record + outbox operation)
                     │
                     ▼
        trigger (startup, online, debounce, timer, manual)
                     │
                     ▼
  push batch ──► per-operation results (applied / merged / conflict / rejected)
                     │
                     ▼
  pull pages ──► apply records + advance cursor (one transaction per page)
```

Key design invariants (full list in [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) §8.2):

1. A local save is an **IndexedDB commit**; no save waits for the network.
2. An operation is **immutable once attempted**; retries reuse the same `operationId`.
3. The server ledger and the state change commit in **one database transaction**, so duplicate delivery has one effect.
4. Per-workspace change sequence is allocated under a row lock, so **sequence order equals commit order**; cursors never skip a later-committing change.
5. Pull never overwrites a record that still has pending local operations.

The full design — requirements, architecture, sync protocol, schema, API, security, testing, failure playbook, and delivery plan — is in [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md).

## Repository layout

```text
.
├── README.md
├── Makefile                         # dev, db-up, db-down, test targets
├── .env.example                     # documented local overrides
├── docs/
│   ├── ARCHITECTURE.md              # reference design and delivery plan
│   └── adr/
│       ├── 0001-tech-baseline.md    # verified toolchain versions and M0 evidence
│       ├── 0002-foundations.md      # M1 development topology and CI
│       └── 0003-identity-and-workspaces.md  # M2 auth, devices, workspaces
├── backend/                         # Spring Boot service (M2: auth, devices, workspaces)
├── frontend/                        # Angular application (M2: auth + workspace UI)
├── infra/compose/compose.yaml       # PostgreSQL 18.7 for local development
├── scripts/                         # dev.sh, java-env.sh
├── spikes/                          # M0 compatibility spikes (see spikes/README.md)
├── e2e/                             # Playwright suites and fault helpers (from M4/M9)
└── .github/workflows/ci.yml         # backend and frontend CI
```

## Quick start

**Prerequisites**

- JDK 25 (Eclipse Temurin recommended). Set `JAVA_HOME` to it; on macOS `scripts/java-env.sh` auto-detects a JDK 25 installation if `JAVA_HOME` points elsewhere.
- Docker with Compose v2.
- Node.js 24.19.0 (see `frontend/.nvmrc`; `nvm use` works) and npm 11.
- Frontend dependencies: run `npm ci --prefix frontend` once after cloning.

**Start everything**

```bash
make dev
```

`make dev` starts the PostgreSQL container (host port 5433), the Spring Boot backend (<http://localhost:8080>), and the Angular dev server (<http://localhost:4200>). The dev server proxies `/api` to the backend, so the browser sees a single origin. Press `Ctrl+C` to stop the backend and frontend; the database container keeps running until `make db-down`.

Open <http://localhost:4200/register> to create an account. Registration creates a personal workspace and signs you in; from there you can switch workspaces, create new ones, and (as owner) add or remove members by email. The first backend start may take a few seconds while Flyway applies migrations and an ephemeral JWT signing key is generated.

Useful URLs:

| URL | Purpose |
|---|---|
| `http://localhost:4200/` | Overview page with sign-in/create-account actions |
| `http://localhost:4200/login`, `/register` | Account pages |
| `http://localhost:4200/w/:workspaceId/overview` | Workspace page and member management (signed in) |
| `http://localhost:8080/api/v1/ping` | Service identity (requires `Authorization: Bearer` token) |
| `http://localhost:8080/actuator/health` | Backend health (public; includes database) |
| `http://localhost:8080/actuator/info` | Application metadata (public) |

API summary (all under `/api/v1`, JSON, RFC 9457 errors):

- `POST /auth/register`, `POST /auth/login` — create a session; return an access token and set the HttpOnly refresh cookie.
- `GET /auth/csrf` — public, returns `204` and bootstraps the readable `XSRF-TOKEN` cookie.
- `POST /auth/refresh` — rotate the refresh session (cookie + `X-XSRF-TOKEN`); `POST /auth/logout` — revoke it and clear the cookies.
- `GET /users/me` — current profile.
- `POST /devices`, `GET /devices`, `DELETE /devices/{id}` — register/list/revoke the user's devices.
- `GET/POST /workspaces`, `GET /workspaces/{id}`, `GET/POST /workspaces/{id}/members`, `DELETE /workspaces/{id}/members/{userId}` — workspace and membership operations (owner-only writes for members).
- Everything except register/login/refresh/logout/csrf and `/actuator/health|info` requires a bearer access token; refresh/logout also require the CSRF header.

**Troubleshooting `make dev`**

- If Angular reports that port 4200 is already in use, a previous dev server is still running: find it with `lsof -nP -iTCP:4200 -sTCP:LISTEN`, stop it, then rerun `make dev` (the same applies to port 8080 for the backend).
- After pulling older commits or changing auth code, clear site cookies for `localhost` if sign-in behaves unexpectedly, and restart `make dev` so the backend picks up the latest classes.
- If Angular exits with `User force closed the prompt` / `ExitPromptError`, the CLI's first-run analytics prompt was closed by a non-interactive shell. This workspace sets `cli.analytics` to `false` in `frontend/angular.json`, and `scripts/dev.sh` exports `NG_CLI_ANALYTICS=false`; an already-running older checkout can also be fixed with `export NG_CLI_ANALYTICS=false` before `make dev`.
- The browser console should be clean on a fresh visit. The app only calls `/auth/refresh` when the readable `fieldsync_session` hint cookie exists, after first calling `/auth/csrf` to obtain the CSRF cookie.

Other targets (`make help` lists them all):

```bash
make db-up        # start PostgreSQL only
make backend      # run the backend (reads .env if present)
make frontend     # run the Angular dev server
make db-down      # stop the database container (keeps its volume)
make test         # backend verify + frontend tests + production build
```

Copy `.env.example` to `.env` to override `DB_PORT`, `DB_NAME`, `DB_USER`, `DB_PASSWORD`, `DB_URL`, or `SERVER_PORT`. `.env` is git-ignored. The backend runs Flyway migrations on startup and Hibernate validates its entity mappings against the migrated schema.

## Testing

```bash
make test             # backend + frontend
make test-backend     # ./mvnw -B verify (Testcontainers PostgreSQL, requires JDK 25 and Docker)
make test-frontend    # Vitest, then production build enforcing bundle budgets
```

Current baseline:

| Suite | Result |
|---|---|
| Backend (`backend/`) | **25 tests** — application/security basics (7), error handling (3), auth flows (11: registration, login, refresh rotation/reuse, CSRF bootstrap/requirement, logout, device revocation, invalid/cross-user tokens), workspace access/roles (4) |
| Frontend (`frontend/`) | **37 tests** across 11 files — auth service (including CSRF-primed session restore), single-flight refresh interceptor, guards, login/register forms, workspace service/page, routes, shell, home, 404 |
| Production build | Initial bundle **288.20 kB raw / 78.93 kB estimated transfer** (budgets: warn 300 kB, error 500 kB); auth pages and workspace views are lazy-loaded chunks |

Backend tests use Testcontainers with the same PostgreSQL 18.7 image digest as Compose; the first run pulls `testcontainers/ryuk` once. Frontend tests use the Angular CLI's Vitest builder with jsdom.

## Technology baseline

Exact versions, commands, and evidence are recorded in [`docs/adr/0001-tech-baseline.md`](docs/adr/0001-tech-baseline.md).

| Component | Baseline |
|---|---|
| JDK / build | Eclipse Temurin **25.0.3** LTS · Maven Wrapper **3.10.2** |
| Spring Boot | **4.2.1** → Spring Framework 7.1.1, Spring Security 7.2.1, Spring Data JPA 4.2.1, Hibernate ORM **7.4.18.Final**, Flyway 12.11.0, Jackson **3.1.9**, PostgreSQL JDBC 42.7.15, Testcontainers 2.0.5 |
| PostgreSQL | **18.7**, image `postgres:18-bookworm@sha256:e742a2668255221388004f3a42b6150a2103f5054ab3a4a93ae9e4f01e551c35` |
| Frontend | Angular CLI **22.3.2**, Angular **22.3.4**, Node **24.19.0**, TypeScript **6.0.3**, RxJS **7.8.2**, Vitest **5.1.2** |
| PWA / browser tests | `@angular/service-worker` **22.3.4**, `@angular/pwa` **22.3.2**, Playwright **1.66.1**, Google Chrome (system channel) |
| API docs (planned, M3) | springdoc-openapi 3.3.x |

## Compatibility spikes

The `spikes/` directory contains the M0 projects that verified the baseline: Boot 4.2.1 + Java 25 + Flyway + Hibernate JSONB + Testcontainers, IndexedDB transaction semantics in a real browser, and an Angular 22 production build launching offline through its service worker. They are documented evidence, not application code; see [`spikes/README.md`](spikes/README.md) for commands and expected results.

## Roadmap

| Milestone | Scope | Status |
|---|---|---|
| **M0** | Compatibility spikes, pinned baseline, ADR-0001 | ✅ Complete |
| **M1** | Repository foundations, Compose dev environment, walking skeleton, CI | ✅ Complete |
| **M2** | Authentication, devices, workspaces (online foundation) | ✅ Complete |
| **M3** | Sync core on the server: push/pull/resolve, merge engine, ledger, concurrency tests | Next |
| **M4** | IndexedDB data layer and project/work item UI through the sync protocol | Planned |
| **M5** | Offline writes, outbox, connectivity, retries, multi-tab coordination | Planned |
| **M6** | Conflict resolution and delete/update reconciliation | Planned |
| **M7** | Bootstrap/resync, crash recovery, performance and scale | Planned |
| **M8** | PWA hardening, session/security edge cases, storage lifecycle | Planned |
| **M9** | Production simulation lab, observability, release readiness | Planned |

Each milestone lists its objective, concepts, deliverables, verification, and definition of done in [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) §17. The same section contains concept maps, and §20 is a reading guide for studying the repository.

## Documentation

- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — the reference design and delivery plan.
- [`docs/adr/`](docs/adr/) — architecture decision records (ADR-0001 baseline, ADR-0002 foundations, ADR-0003 identity and workspaces).
- [`spikes/README.md`](spikes/README.md) — how to run the M0 compatibility spikes.
- [`frontend/README.md`](frontend/README.md) — frontend scripts and structure.

## Contributing

- Read the relevant part of `docs/ARCHITECTURE.md` and the ADRs before changing behaviour; use an ADR for decisions that alter the architecture.
- Keep changes small and covered by tests at the lowest layer that proves the behaviour. Sync-affecting changes must be checked against the invariants in §8.2 and the failure matrix in §8.14.
- Use the review checklist in §19.5 in pull requests and update OpenAPI, docs, and engineering notes with the code.
- CI must pass: backend `./mvnw -B verify`, frontend tests, and the production build with bundle budgets.
