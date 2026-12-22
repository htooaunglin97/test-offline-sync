# FieldSync

FieldSync is an **offline-first work item tracker**: an Angular single-page application backed by a Spring Boot service and PostgreSQL. Users can keep working when the network is unavailable — creating, editing, and deleting projects and work items on their device — and synchronize automatically when connectivity returns.

The design goes beyond response caching. The browser and the server hold independently changing replicas, and a small synchronization protocol reconciles them without losing acknowledged edits, duplicating operations, or silently overwriting concurrent changes.

> **Project status**
> The architecture is defined and the M0 compatibility spikes are complete. Application code under `backend/`, `frontend/`, `e2e/`, and `infra/` is built from M1 onward. The `spikes/` directory contains throwaway verification projects, not the application implementation. See [Roadmap](#roadmap) and [`docs/adr/0001-tech-baseline.md`](docs/adr/0001-tech-baseline.md).

## Highlights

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
├── README.md                  # this file
├── docs/
│   ├── ARCHITECTURE.md        # reference design and delivery plan
│   └── adr/
│       └── 0001-tech-baseline.md
├── spikes/                    # M0 compatibility spikes (see spikes/README.md)
│   ├── backend-spike/         # Boot 4.2.1 + Java 25 + PostgreSQL + Flyway + Hibernate JSONB
│   ├── indexeddb-spike/       # IndexedDB transaction semantics in a real browser
│   └── frontend-spike/        # Angular 22 + PWA offline launch
├── backend/                   # Spring Boot application            (from M1)
├── frontend/                  # Angular application                 (from M1)
├── e2e/                       # Playwright suites and fault helpers (from M4/M9)
├── infra/                     # Compose, nginx, Dockerfiles         (from M1/M9)
├── scripts/                   # seed/load/development helpers       (from M1/M7)
└── .github/workflows/         # CI                                   (from M1)
```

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

## Running the M0 spikes

Prerequisites: JDK 25 (`JAVA_HOME` pointing at it), Docker with Compose, Node 24.19+ and npm, and Google Chrome. Detailed notes and expected results are in [`spikes/README.md`](spikes/README.md).

```bash
# 1) Backend: Boot 4.2.1 + Java 25 + Flyway + Hibernate JSONB + Testcontainers
cd spikes/backend-spike
JAVA_HOME=/path/to/temurin-25 ./mvnw -B test

# Optional: run against Compose PostgreSQL 18.7 and check /actuator/health
docker compose up -d db
JAVA_HOME=/path/to/temurin-25 ./mvnw -B -DskipTests package
JAVA_HOME=/path/to/temurin-25 java -jar target/spike-0.0.1-SNAPSHOT.jar --server.port=18080
curl http://localhost:18080/actuator/health

# 2) IndexedDB transaction semantics in a real browser
cd ../indexeddb-spike
npm install
npx playwright test

# 3) Angular 22 production build + service worker offline launch
cd ../frontend-spike
npm ci
CI=true npm test -- --watch=false
npm run build
npx playwright test -c playwright.pwa.config.mjs
```

## Roadmap

| Milestone | Scope | Status |
|---|---|---|
| **M0** | Compatibility spikes, pinned baseline, ADR-0001 | ✅ Complete |
| **M1** | Repository foundations, Compose dev environment, walking skeleton, CI | Next |
| **M2** | Authentication, devices, workspaces (online foundation) | Planned |
| **M3** | Sync core on the server: push/pull/resolve, merge engine, ledger, concurrency tests | Planned |
| **M4** | IndexedDB data layer and project/work item UI through the sync protocol | Planned |
| **M5** | Offline writes, outbox, connectivity, retries, multi-tab coordination | Planned |
| **M6** | Conflict resolution and delete/update reconciliation | Planned |
| **M7** | Bootstrap/resync, crash recovery, performance and scale | Planned |
| **M8** | PWA hardening, session/security edge cases, storage lifecycle | Planned |
| **M9** | Production simulation lab, observability, release readiness | Planned |

Each milestone lists its objective, concepts, deliverables, verification, and definition of done in [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) §17. The same section contains concept maps and a suggested study path in §20.

## Documentation

- [`docs/ARCHITECTURE.md`](docs/ARCHITECTURE.md) — the reference design and delivery plan.
- [`docs/adr/0001-tech-baseline.md`](docs/adr/0001-tech-baseline.md) — verified toolchain versions, commands, and M0 evidence.
- [`spikes/README.md`](spikes/README.md) — how to run the compatibility spikes.

## Contributing

- Read the relevant part of `docs/ARCHITECTURE.md` and the ADRs before changing behaviour; use an ADR for decisions that alter the architecture.
- Keep changes small and covered by tests at the lowest layer that proves the behaviour. Sync-affecting changes must be checked against the invariants in §8.2 and the failure matrix in §8.14.
- Use the review checklist in §19.5 in pull requests and update OpenAPI, docs, and engineering notes with the code.
