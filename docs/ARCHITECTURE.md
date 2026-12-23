# FieldSync — Architecture and Delivery Plan

| | |
|---|---|
| **Project** | **FieldSync** — an offline-first work item tracker |
| **Status** | M0 compatibility spikes, M1 foundations, and M2 identity/devices/workspaces are complete (see ADR-0001, ADR-0002, ADR-0003). Next milestone: M3 (synchronization core on the server). |
| **Date** | 2026-12-22 |
| **Stack** | Angular 22 + Spring Boot 4.2 + Java 25 + PostgreSQL + Flyway + Hibernate ORM + Docker |
| **Scope** | Reference design for the application: requirements, architecture, data model, API, delivery plan, and engineering guide |

> **About this document**
> This is a living engineering document. It records what FieldSync does, why the architecture is shaped this way, and how the system is built and verified. Sections 1–16 are the reference design, §17 is the delivery plan and concept guide, and §18–§22 cover risks, quality criteria, the repository guide, architecture decisions, and sources.
> Code, identifiers, diagrams, ADRs, READMEs, and API contracts are written in English.

**Contents**

1. [Version verification](#0-version-verification-as-of-2026-12-22)
2. [Project overview and problem statement](#1-project-overview-and-problem-statement)
3. [Functional requirements](#2-functional-requirements) · [Non-functional requirements](#3-non-functional-requirements) · [Scope](#4-recommended-application-features-and-scope)
4. [High-level architecture](#5-high-level-system-architecture) · [Frontend](#6-frontend-architecture) · [Backend](#7-backend-architecture)
5. [**Synchronization architecture**](#8-synchronization-architecture-core) · [Database schema](#9-database-schema-proposal) · [API proposal](#10-api-endpoint-proposal) · [ERD](#93-entity-relationship-diagram)
6. [Folder structures](#12-folder-structures) · [Auth and authorization](#13-authentication-and-authorization-approach)
7. [Testing strategy](#14-testing-strategy) · [Production simulation and debugging](#15-production-simulation-and-debugging-playbook) · [Docker and local development](#16-docker-and-local-development-environment)
8. [Milestones and engineering guide](#17-milestones-and-engineering-guide) (incl. [frontend concept map](#174-concept-map--frontend-topics) and [backend concept map](#175-concept-map--backend-topics))
9. [Risks](#18-risks-and-technical-challenges) · [Definition of Done](#19-definition-of-done) · [Repository guide and study path](#20-repository-guide-and-study-path)
10. [**Architecture decision register**](#21-architecture-decision-register) · [References](#22-references)

---

## 0. Version verification (as of 2026-12-22)

The versions below were checked against official documentation and release pages, then **verified by the M0 compatibility spikes**. Exact patches are pinned with Maven Wrapper, the Boot parent/BOM, the npm lockfile, and Docker image digests; see **`docs/adr/0001-tech-baseline.md`** for commands and evidence. Never use `:latest`.

| Component | Verified baseline (M0) | Facts, compatibility notes, and spike evidence |
|---|---|---|
| Java | **Eclipse Temurin 25.0.3 (LTS)** | Spring Boot 4.2 requires Java 17 minimum and supports up to Java 27. M0 compiled with `javac [release 25]` (class-file major version 69). Keep Maven toolchain/`JAVA_HOME` explicit: the development machine defaulted to Java 21 until overridden. |
| Build tool | **Maven 3.10.2** via Maven Wrapper (wrapper 3.3.4) | Boot 4.2 requires Maven 3.6.3+. Wrapper pins 3.10.2 so local Maven installs do not matter. |
| Spring Boot | **4.2.1** (4.2.0 GA was 2026-11-19; 4.2.1 is the current patch at M0) | Requires Spring Framework 7.1+, Java 17+. OSS support runs to 31 Dec 2027. Spring Initializr's metadata id `4.2.1.RELEASE` is not a valid Maven version; use `4.2.1` in the POM. Boot 4 uses modular starters (`spring-boot-starter-webmvc`, `-flyway`, `-data-jpa-test`, `spring-boot-testcontainers`, etc.). |
| Managed by the Boot 4.2.1 BOM | Spring Framework **7.1.1** · Spring Security **7.2.1** · Spring Data JPA **4.2.1** (BOM 2026.1.1) · **Hibernate ORM 7.4.18.Final** · Flyway **12.11.0** · PostgreSQL JDBC **42.7.15** · **Jackson 3.1.9** · Testcontainers **2.0.5** | Do not override managed versions without a reason. Boot 4 uses **Jackson 3** (`tools.jackson.*`), not Jackson 2. Boot 4 moved auto-configuration/test classes into new modules/packages — generate from Initializr and check the migration guide before copying older snippets. |
| Hibernate | **7.4.18.Final** (managed; do not pin separately) | JSONB mapping with `@JdbcTypeCode(SqlTypes.JSON)` and `Map<String, Object>` **works out of the box** with Boot 4.2.1 + Jackson 3.1.9; no `hibernate.type.json_format_mapper` property was required in M0. PostgreSQL `jsonb` type, JSON operators, and round-trip through Hibernate were verified in the spike. Fallback if a future patch regresses: set the format mapper explicitly or use `JdbcClient` for revisions. |
| PostgreSQL | **18.7**, image `postgres:18-bookworm@sha256:e742a2668255221388004f3a42b6150a2103f5054ab3a4a93ae9e4f01e551c35` | M0 verified PostgreSQL 18.7 in Compose and Testcontainers with the same digest (Debian bookworm was already available locally; the alpine pull timed out on this network). PostgreSQL 19.0 exists (released 2026-11-19) and remains acceptable if the team prefers newest. **PG18 detail**: PGDATA is `/var/lib/postgresql/18/docker`; mount the volume at `/var/lib/postgresql`, not the old `/var/lib/postgresql/data`. |
| Angular | **CLI/build 22.3.2**, framework **22.3.4** (resolved in the lockfile from `^22.3.0`) | Angular 22 requires Node `^22.22.3 || ^24.15.0 || ^26.0.0`, TypeScript `>=6.0 <6.1`, RxJS `^6.5.3 || ^7.4.0`. Environment: **Node 24.19.0**, npm 11.17.0, TypeScript **6.0.3**, RxJS **7.8.2** (satisfies `^7.4.0`). Angular 22 is zoneless-first; new apps default to **OnPush**; **Signal Forms** are stable (the core implementation uses Reactive Forms; Signal Forms are evaluated separately in M6). |
| Angular unit tests | **Vitest 5.1.2** + jsdom 31.3.0 (`@angular/build:unit-test`) | Default unit-test builder for new Angular 22 workspaces; Karma/Jasmine are no longer the default. `TestBed` remains the component/service testing API. M0 ran the generated spec successfully. |
| Angular PWA | `@angular/service-worker` **22.3.4**, schematic `@angular/pwa` **22.3.2** | The built-in service worker still works, but Angular's docs describe it as limited-feature and security-fix maintained, recommending native APIs for advanced cases. We use it **only to cache the app shell**, isolate it behind our own update logic, and treat replacing it with a custom service worker as a future option. M0 verified an offline launch from a production build. |
| API docs | **springdoc-openapi 3.3.x** | The springdoc compatibility table lists 3.2.1–3.3.x for Spring Boot 4.2.x. Pin the exact patch and verify generated OpenAPI output in M3. |
| Local tooling | Docker **29.8.2**, Docker Compose **v5.5.0**, Google Chrome **159** for Playwright (`channel: 'chrome'`), Playwright **1.66.1** | Exact versions and commands are recorded in ADR-0001. Testcontainers needs Ryuk (`testcontainers/ryuk:0.14.0`), pulled once on first run. |

**Compatibility rules**

1. **Pin everything that affects a build**: Maven Wrapper, Boot BOM, Angular/Node/TS versions, Docker image tags/digests, GitHub Actions versions.
2. **One source of truth per concern**: the Boot BOM owns server library versions; Angular CLI/`package.json` owns frontend versions; Spring Initializr bootstraps the correct Boot 4 module layout.
3. **M0 proves risky integrations before feature work**: Java 25 + Boot 4.2; Hibernate 7.4 JSONB + Jackson 3; Flyway + PostgreSQL in Testcontainers; Angular 22 production build + service worker offline start; IndexedDB in a real browser.
4. **Official docs over blog posts.** When they conflict, verify against the versioned official documentation and record the evidence in the spike notes.

---

## 1. Project overview and problem statement

### 1.1 The real problem

Traditional web applications assume the network is present. Every save is an HTTP request; if the network or server is unavailable, the user cannot work. "Just add a cache" does not solve this.

A cache is a copy that makes **reads** faster. It does not answer the hard questions: Where do offline creates, edits, and deletes live? When are they sent? What happens if a request times out after the server processed it? What if two devices edited the same record? How do we prevent duplicate data when a request is retried? How do we recover if the browser crashes mid-sync?

FieldSync is therefore about **replicating data between two independently changing replicas**:

- **Local replica (browser / IndexedDB)**: a durable working copy. It accepts reads and writes with or without a network and survives refresh and restart.
- **Server replica (PostgreSQL)**: the authoritative state. It enforces authorization, coordinates devices, and keeps the audit/history needed to resolve divergence.
- **Sync protocol**: the mechanism that reconciles the two replicas without losing acknowledged work, creating duplicates, or silently overwriting concurrent edits. This is the heart of the project.

### 1.2 Goals

| Goal | What it means in practice |
|---|---|
| **Working application** | Users can create, edit, and delete records online or offline; changes survive refresh/restart; reconnecting syncs automatically; conflicts are detected and resolvable; retries never duplicate data. |
| **Correctness under failure** | No acknowledged local write is lost to sync, server, or application-crash failures. Concurrent edits merge or surface as conflicts, and retry or duplicate delivery never produces a second effect. |
| **Operability** | Failures can be diagnosed from logs, metrics, audit data, and in-app diagnostics, and the behaviour is covered by repeatable automated tests. |
| **Maintainability** | Clear module boundaries, documented decisions (ADRs), explicit invariants, and a design that can be reasoned about and extended without hidden coupling. |
| **Transferable design** | The sync protocol and its trade-offs are documented well enough to be adapted to other offline-capable applications with different scale, platforms, or business rules. |

### 1.3 What "offline-first" means here

- A UI action is **saved when the IndexedDB transaction commits**. The UI never waits for the server to acknowledge a local write.
- The **server is authoritative**, but it does not discard local work. It merges when it can and escalates genuine conflicts to a human when it cannot.
- The network is **optional**. Being offline is a normal operating condition, not an exceptional error path.

### 1.4 Success statement

The project is successful when all of the following are demonstrable:

1. Create, update, and delete records while the browser is offline.
2. Refresh, close, and reopen the browser without losing local changes.
3. Reconnect and see synchronization start automatically.
4. Fail synchronization, observe retry with backoff, and lose no work.
5. Edit the same record on two devices and resolve the resulting conflict without silent data loss.
6. See synchronization status for every record and overall sync health.
7. Replay or duplicate sync requests without creating duplicate data or double-applying effects.
8. Diagnose any failure from logs, metrics, audit data, and in-app diagnostics.
9. Demonstrate the architecture end to end, including a two-device merge/conflict and recovery from an interrupted sync.

### 1.5 Explicit assumptions

- Primary clients are desktop browsers (latest two stable versions of Chrome, Edge, Firefox) with a responsive mobile layout; Chrome Android is smoke-tested. Safari/iOS hardening is out of scope for v1.
- A user logs in and performs the first sync while online; brand-new-user registration is online-only.
- Workspace membership management (adding/removing members) is online-only; the resulting cache is available offline.
- Data is text/scalar fields only. Attachments and real-time collaboration are out of scope for v1.
- Each browser profile represents one device/installation. Private browsing or cleared site data may lose local unsynced changes; the app detects and communicates this.
- One backend instance is the only writer to its PostgreSQL database. Scaling to multiple backend instances is discussed, but not required for v1.
- All UI, code, docs, and identifiers are in English.

---

## 2. Functional requirements

Priority: **MUST** = required for MVP, **SHOULD** = expected in MVP, **COULD** = stretch, **WON'T** = explicitly not in v1.

### 2.1 Accounts, sessions, and devices

| ID | Requirement | Priority |
|---|---|---|
| FR-AUTH-01 | User can register and log in with email + password. Registration is online-only. | MUST |
| FR-AUTH-02 | Sessions use a short-lived access token and a refresh token. | MUST |
| FR-AUTH-03 | Refresh tokens rotate; reuse of an already-used token is detected and revokes the token family. | MUST |
| FR-AUTH-04 | User can log out. Logout while pending changes exist is handled explicitly (warn, let the user cancel, or confirm discarding/exporting). | MUST |
| FR-AUTH-05 | Each browser installation is registered as a **device** owned by the user. The user can list and revoke devices. | MUST |
| FR-AUTH-06 | Session expiry or device revocation never destroys unsynced local work silently; after re-authentication the queue resumes. | MUST |
| FR-AUTH-07 | Password reset, email verification, MFA. | COULD (not v1) |

### 2.2 Workspaces, projects, and work items

| ID | Requirement | Priority |
|---|---|---|
| FR-WS-01 | Registration creates a personal workspace. A user can belong to multiple workspaces. | MUST |
| FR-WS-02 | Roles: `OWNER`, `MEMBER`. An owner can add an existing user by email and remove members. | MUST |
| FR-WS-03 | The user can see and switch workspaces offline using cached workspace data. | MUST |
| FR-WS-04 | A member assigned to a work item cannot be removed until the item is reassigned/unassigned. | SHOULD |
| FR-WS-05 | Invitations, ownership transfer, custom roles. | WON'T (v1) |
| FR-DOM-01 | Within a workspace, users can create and edit **Projects**. Projects are archived, never deleted (no cascade-delete problem). | MUST |
| FR-DOM-02 | Within a project, users can create, edit, and delete **WorkItems** with fields: `title`, `description`, `status` (TODO/IN_PROGRESS/BLOCKED/DONE), `priority` (LOW/MEDIUM/HIGH/URGENT), `assigneeId` (nullable), `dueDate` (nullable, date-only). | MUST |
| FR-DOM-03 | A work item's assignee must be a member of its workspace, and its project must belong to the same workspace. | MUST |
| FR-DOM-04 | Filter work items by project and status, offline, from local data. | SHOULD |
| FR-DOM-05 | Comments, attachments, tags, subtasks, recurring tasks. | COULD / WON'T (v1) |

**Why this domain:** Field workers editing work items with unreliable connectivity is a natural offline-first enterprise scenario. The Project → WorkItem relationship gives us dependent operations, and multi-field records give us meaningful field-level conflicts. Comments and attachments would add a separate, large problem space (child records, binary sync), so they are excluded from v1.

### 2.3 Offline usage

| ID | Requirement | Priority |
|---|---|---|
| FR-OFF-01 | After the first successful online load, the app launches and navigates with no network. | MUST |
| FR-OFF-02 | Projects and work items can be created, updated, and deleted offline with immediate UI feedback. | MUST |
| FR-OFF-03 | Offline changes survive refresh, tab close/reopen, and OS restart. | MUST |
| FR-OFF-04 | Validation and local queries/filters work offline. | MUST |
| FR-OFF-05 | Each record shows a sync status: `Synced`, `Pending`, `Blocked`, `Conflict`, `Failed` (permanent). | MUST |
| FR-OFF-06 | Storage quota errors, blocked database upgrades, and unavailable local storage are surfaced clearly without silent data loss. | MUST |
| FR-OFF-07 | The user can clear local data for this device, with an explicit warning and export option when pending changes exist. | SHOULD |

### 2.4 Synchronization

| ID | Requirement | Priority |
|---|---|---|
| FR-SYNC-01 | Detect connectivity changes, treating server reachability as distinct from `navigator.onLine`. | MUST |
| FR-SYNC-02 | Sync triggers: app start, online/reachability restored, local write (debounced), manual "Sync now", periodic while online and visible (~60s), tab becomes visible. | MUST |
| FR-SYNC-03 | Push local pending operations in batches; the server returns a result per operation. | MUST |
| FR-SYNC-04 | Pull is cursor-based and incremental, paginated; no cursor means bootstrap (full current state). | MUST |
| FR-SYNC-05 | Push runs before pull. | MUST |
| FR-SYNC-06 | Each record has a server-generated monotonically increasing `version`; clients send the `baseVersion` they edited from. | MUST |
| FR-SYNC-07 | Each operation carries a client-generated UUID `operationId` (idempotency key); duplicate delivery returns the original result. | MUST |
| FR-SYNC-08 | Retries use exponential backoff with jitter; retryable and permanent errors are distinguished. | MUST |
| FR-SYNC-09 | Partial batch failures are supported: one failing operation does not roll back the others. | MUST |
| FR-SYNC-10 | Deletions sync via tombstones so other devices learn the record was deleted. | MUST |
| FR-SYNC-11 | Server timestamps are returned for display/audit, but never used for sync ordering. | MUST |
| FR-SYNC-12 | Only one sync run executes at a time across triggers and tabs. | MUST |
| FR-SYNC-13 | Sync requests carry `X-Sync-Protocol-Version`; unsupported versions are rejected explicitly, and responses echo `protocolVersion`. | SHOULD |
| FR-SYNC-14 | A Sync Center shows last sync, current phase, pending count, retry schedule, failed ops, conflicts, recent runs, and a manual retry. | SHOULD |
| FR-SYNC-15 | Real-time server push via WebSocket/SSE. | WON'T (v1) |
| FR-SYNC-16 | Must not depend on the Background Sync API (inconsistent browser support); sync runs only while the app is open. | MUST (constraint) |

### 2.5 Conflicts and delete reconciliation

| ID | Requirement | Priority |
|---|---|---|
| FR-CONF-01 | When versions diverge, the server performs field-level **three-way merge**. | MUST |
| FR-CONF-02 | If both sides changed the same field to different values, that is a **true conflict**; it is not resolved automatically. | MUST |
| FR-CONF-03 | The resolver shows base / local / server per field and lets the user keep local, keep server, or edit the final value. | MUST |
| FR-CONF-04 | Local DELETE vs server UPDATE and local UPDATE vs server DELETE are handled explicitly. | MUST |
| FR-CONF-05 | A resolution against an outdated server version is rejected with the latest server snapshot, and the user re-decides. | MUST |
| FR-CONF-06 | Conflicts are listed in the Sync Center and shown as a banner on the affected record. | SHOULD |
| FR-CONF-07 | Custom per-field merge policies, offline conflict resolution. | COULD / WON'T (v1; resolution is online) |

### 2.6 Observability, audit, and operations

| ID | Requirement | Priority |
|---|---|---|
| FR-OBS-01 | Structured server logs with `traceId`, `workspaceId`, `deviceId`, `operationId`, `outcome`; never tokens, passwords, or record content. | MUST |
| FR-OBS-02 | Actuator health/metrics and Micrometer sync metrics (results, conflicts, retries, durations). | SHOULD |
| FR-OBS-03 | Security-relevant and significant data events are recorded in `audit_events`. | SHOULD |
| FR-OBS-04 | The client keeps a bounded recent-run log and exposes a sanitised "Copy diagnostics" action. | COULD |

---

## 3. Non-functional requirements

These are **targets for the reference local/staging environment**, not production SLAs. Each is written so it can be measured or tested.

| ID | Quality attribute | Target / requirement |
|---|---|---|
| NFR-REL-01 | **No silent data loss** | No acknowledged local write (committed IndexedDB transaction) is lost due to sync, network, server, or application-crash failures in the failure matrix (§8.14, §15.3). Divergence surfaces as a conflict the user decides. Browser/OS eviction of origin storage is an environment limitation (possible without the `persist()` grant); it is detected, surfaced honestly, and mitigated by eager sync and persistence requests — never claimed impossible. |
| NFR-REL-02 | **Durability boundary** | "Saved" is shown only after the IndexedDB `readwrite` transaction commits. In-memory state is never trusted as durable. |
| NFR-REL-03 | **No duplicates / no lost updates** | Repeating an operation has one effect. Concurrent updates never leave one update silently overwritten. |
| NFR-CONS-01 | **Eventual consistency** | With connectivity restored and no true conflicts, all online devices converge to the server state within bounded time. |
| NFR-CONS-02 | **Read-your-writes locally** | A user's own change is visible immediately without waiting for sync. |
| NFR-SEC-01 | **Authentication** | Access tokens live 10–15 minutes; refresh tokens rotate with reuse detection; passwords hashed with Argon2id. |
| NFR-SEC-02 | **Authorization** | The server checks workspace access on every request. Client guards are UX only. Cross-workspace access attempts fail. |
| NFR-SEC-03 | **Browser security** | Access token in memory only; refresh token in an HttpOnly cookie; CSRF protection for cookie endpoints; CSP; Angular sanitisation; no tokens in localStorage. |
| NFR-SEC-04 | **Local data honesty** | IndexedDB is readable by any script of the same origin (and by anyone with device access). We never claim it is encrypted. A PIN/app lock is an optional extension with a proper threat model. |
| NFR-PERF-01 | **Local interaction** | UI feedback < 100 ms and single-record IndexedDB commit < 200 ms on a normal laptop/mid-range phone. |
| NFR-PERF-02 | **Sync throughput (baseline)** | In local Compose: 1,000 pending ops sync in < 60 s with batch size 25; 5,000 work items bootstrap in < 15 s with page size 100. Baseline is measured and recorded in M7. |
| NFR-PERF-03 | **Query health** | No N+1 queries; list/pull queries verified with `EXPLAIN` to use indexes. |
| NFR-PERF-04 | **Frontend budget** | Initial JS < 300 KB gzipped; initial load < 2 s on simulated Fast 3G/mid-tier CPU in Lighthouse. Sync Center and conflict resolver are lazy-loaded. |
| NFR-SCALE-01 | **Bounded resources** | Outbox, sync run history, batch size, pull page size, and history growth have explicit limits/policies. |
| NFR-SCALE-02 | **Documented write trade-off** | Writes serialize per workspace (stream lock). The throughput limit is understood, measured, and alternatives are documented (§8.8). |
| NFR-USE-01 | **Clarity of sync state** | The user always knows "saved on this device, not yet synced". A save never turns into a vanished spinner. |
| NFR-A11Y-01 | **Accessibility** | WCAG 2.2 AA target: keyboard operation, visible focus, semantic HTML, labelled fields/errors, dialog focus management, contrast, `aria-live` sync announcements, reduced motion. |
| NFR-RESP-01 | **Responsive** | Usable from 360 px phones to 1440 px desktops; mobile is the primary field form factor. |
| NFR-OBS-01 | **Investigability** | A sync failure can be traced client → server → database using `operationId`, `deviceId`, and `traceId`. |
| NFR-MAINT-01 | **Testability** | Merge, backoff, state transitions, and cursor logic are pure/deterministic where possible; time is injected via `Clock`. |
| NFR-MAINT-02 | **Documentation** | ADRs, README, OpenAPI, runbook, and failure playbook are maintained. |
| NFR-COMPAT-01 | **Browsers** | Latest two stable versions of Chrome, Edge, Firefox on desktop; Chrome Android for responsive smoke tests. Safari/iOS is not primary in v1. |
| NFR-COMPAT-02 | **API evolution** | Additive by default. Breaking changes require a new API major version or protocol version with a transition plan. |
| NFR-PRIV-01 | **Data minimisation** | Store locally only what offline use requires; never put record content in logs or analytics. |

---

## 4. Recommended application features and scope

### 4.1 MVP (M0–M9)

**FieldSync — offline-first field work tracker**

- Email/password auth, rotating refresh sessions, device registration and revocation
- Workspaces with OWNER/MEMBER membership
- Projects (create/edit/archive) and WorkItems (create/edit/delete, assignee, status, priority, due date)
- Full offline CRUD in IndexedDB, durable across refresh/restart
- Installable PWA with an offline app shell
- Sync engine: outbox, coalescing of unsent edits, dependency chains, push batches, cursor-based paginated pull, bootstrap + incremental sync, retry/backoff, manual sync
- Server-side three-way merge, conflict records, manual resolver, delete/update reconciliation, stale-resolution detection
- Idempotency ledger, duplicate handling, partial batch results
- Multi-device and multi-tab correctness
- Sync Center, per-record sync badges, connectivity banner
- Structured logs, audit events, Actuator/Micrometer metrics
- Automated tests at every layer, E2E failure scenarios, and a production simulation lab

### 4.2 Stretch goals (after MVP)

- Work item comments (child records and more dependency cases)
- Attachments/file sync (binary chunking, resumable upload, content-addressed storage — effectively its own project)
- Real-time notification via SSE/WebSocket ("pull now" signal)
- Optional local app lock (PIN/WebAuthn) with proper key derivation and an explicit threat model
- Per-field merge policies (for example, status workflow rules)
- Live collaboration / CRDT/OT exploration
- Admin console, Prometheus + Grafana dashboards
- Safari/iOS hardening

### 4.3 Explicitly out of scope for v1

- Microservices, message brokers (Kafka/RabbitMQ), or a separate sync service
- CRDT/OT-based text collaboration
- Offline registration/login for brand-new users
- End-to-end encrypted local storage
- Complex roles, billing, notifications, file storage
- Dependency on the Background Sync API
- Multi-region deployment, sharding, high-throughput write partitioning

### 4.4 Domain dictionary

| Term | Meaning |
|---|---|
| **Workspace** | Tenant and authorization boundary. Each sync stream belongs to one workspace. |
| **Record / Entity** | A synced object (`Project`, `WorkItem`). Its ID is a client-generated UUID. |
| **Operation** | One local intent on a record: `CREATE`, `UPDATE`, or `DELETE`. Each has an immutable `operationId`. |
| **Outbox** | IndexedDB store of operations not yet acknowledged (pending, in-flight, retrying, blocked, or failed). |
| **Base snapshot** | The last known server state of a record and its `version`; the starting point for local changes and three-way merge. |
| **Version** | Per-record server counter, incremented by 1 on every accepted change. Used for conflict detection. |
| **Revision** | Immutable server snapshot for a specific version. Supplies the base for three-way merge. |
| **Change log / Stream** | Commit-ordered list of workspace changes; its `seq` is used as the pull cursor. |
| **Cursor** | Last stream position the client has applied. Incremental pull returns `seq > cursor`. |
| **Tombstone** | Deletion marker (`deleted_at` plus a new version) that lets other devices learn about a delete. |
| **Conflict** | An operation that cannot be merged automatically; a human decision or explicit policy is required. |
| **Idempotency key** | A key (here `operationId`) making repeated delivery of one operation have one effect. |
| **Sync run** | One triggered execution of push followed by pull. |

---

## 5. High-level system architecture

### 5.1 Architectural style and rationale

**Modular monolith (Spring Boot) + SPA/PWA (Angular) + single PostgreSQL database.**

- **No microservices.** A sync operation must atomically update current state, revision history, change log, idempotency ledger, and audit in **one database transaction**. Splitting the database would introduce distributed transactions/outbox/eventual consistency between services and obscure the core problem we are here to learn.
- **No message broker.** A client-driven push/pull protocol is sufficient; a broker adds another at-least-once delivery layer we would then have to solve again.
- **Same-origin deployment.** Static Angular assets are served by a reverse proxy; `/api` is routed to the backend. This keeps cookies first-party and eliminates CORS complexity. In development, the Angular dev-server proxy provides the same topology.

### 5.2 System diagram

```mermaid
flowchart LR
  subgraph Browser["Browser (PWA, same-origin)"]
    UI["Angular UI<br/>Standalone components + Signals"]
    FACADE["Feature facades / stores<br/>in-memory projections"]
    SW["Angular Service Worker<br/>app shell only (no /api caching)"]
    CONN["Connectivity + server reachability monitor"]
    subgraph IDB["IndexedDB — durable local working copy"]
      ENT["projects / workItems"]
      OUT["outbox"]
      CONF["conflicts"]
      META["syncState / meta / workspaces"]
    end
    SYNC["Sync Engine<br/>single-flight · outbox · backoff · cursor"]
    UI --> FACADE
    FACADE --> IDB
    UI --> SYNC
    SYNC --> IDB
    SYNC --> CONN
    SW -. "serves static app shell" .-> UI
  end

  subgraph Server["Spring Boot 4.2 modular monolith"]
    SEC["Spring Security<br/>JWT resource server · device check"]
    API["REST API /api/v1<br/>OpenAPI"]
    AUTH["auth module<br/>users · tokens · devices"]
    WS["workspace module<br/>workspaces · memberships"]
    DOM["project + workitem modules<br/>current state · domain rules"]
    SYNCAPI["sync module<br/>push · pull · resolve"]
    MERGE["Merge & conflict engine"]
    AUD["audit + metrics"]
    SEC --> API
    API --> AUTH
    API --> WS
    API --> DOM
    API --> SYNCAPI
    SYNCAPI --> MERGE
    SYNCAPI --> DOM
    SYNCAPI --> AUD
  end

  PG[("PostgreSQL<br/>current tables · record_revisions · change_log<br/>sync_streams · sync_operations · sync_conflicts · audit_events")]

  Browser -- "HTTPS JSON /api/v1" --> Server
  Server --> PG
```

### 5.3 Responsibility split

| Concern | Frontend (Angular / IndexedDB) | Backend (Spring Boot) | Database (PostgreSQL) |
|---|---|---|---|
| Current data | Local materialised records + base snapshots | Canonical current records | `projects`, `work_items` |
| Local edits | Record change + outbox operation in **one IndexedDB transaction** | — | — |
| Auth | Access token in memory, cached profile/session marker, guards | Authenticate, authorise, issue/rotate tokens, device revocation | `users`, `refresh_tokens`, `devices`, `workspace_members` |
| Conflict detection | Collect base/local state, render resolver | **Authoritative** detection and merge using history | `record_revisions`, `sync_conflicts` |
| Idempotency | Stable `operationId`; never mutate an attempted op | Ledger lookup + same-transaction insert | `sync_operations` PK `operation_id` |
| Ordering | Per-device `clientSeq`, dependency chains, push order | Workspace stream allocation under row lock | `sync_streams.last_change_seq`, `change_log` |
| Change feed | Cursor per workspace; apply page and cursor atomically | Serve changes after cursor, paginate, include tombstones | `change_log` PK `(workspace_id, seq)` |
| Recovery | Reset in-flight to pending on start; retry with backoff | Transactions, optimistic/pessimistic locking, retries | Constraints, FKs, unique indexes, WAL durability |
| Observability | Sync Center, record badges, diagnostics | Structured logs, Micrometer, Actuator, audit | `audit_events`, ledger/revision history |

### 5.4 Architectural principles

1. **The server is authoritative for versions and merge decisions.** Client timestamps/versions never have authority.
2. **A local save is an IndexedDB commit.** No save waits on the network.
3. **Push before pull.** Present local intent to the server and receive the outcome before pulling changes made by others.
4. **Single writer inside each coordination domain.** On the server, a workspace stream row lock serialises record mutations; on the client, a Web Lock ensures one sync run at a time.
5. **An operation is immutable once attempted.** Never change its identity or payload; create a new operation instead.
6. **Order by sequence, not by clocks.** Client or server timestamps never determine sync order.
7. **History is first-class sync data.** Without the base revision, three-way merge is impossible.
8. **Deletes are data.** Without tombstones, deleted records can resurrect on other devices.
9. **At-least-once delivery + idempotent processing = effectively once.** The network cannot guarantee exactly-once delivery.
10. **Additive evolution.** Old/new client and server combinations are handled deliberately with API and protocol versioning.

---

## 6. Frontend architecture

### 6.1 Principles

- **Local-first UX**: every screen reads from and writes to IndexedDB. The server is not the synchronous data source of the UI.
- **Feature-based folders**: organise by feature (auth, workspaces, projects, work-items, sync, conflicts), not by technical layer alone.
- **Standalone components everywhere**; no `NgModule` (Angular 22 default).
- **Zoneless + OnPush + Signals**: follow Angular 22 defaults; no `zone.js`.
- **Smart vs presentational separation**.
- **No direct IndexedDB access from components**: component → facade/data service → repository → IndexedDB abstraction.

### 6.2 Layer diagram

```mermaid
flowchart TD
    C["Smart components / routed pages"] --> F["Feature facades & stores (signals)"]
    P["Presentational components<br/>inputs / outputs only"] -.-> C
    F --> D["Domain data services<br/>ProjectRepository · WorkItemRepository"]
    F --> S["SyncFacade (signals)"]
    D --> L["IndexedDB abstraction<br/>LocalDatabase · transaction helper · typed stores"]
    D --> B["LocalChangeBus<br/>in-tab stream + BroadcastChannel"]
    S --> E["Sync Engine"]
    E --> O["OutboxRepository · ConflictRepository · SyncStateRepository"]
    O --> L
    E --> A["Typed API client<br/>auth · workspace · sync"]
    A --> H["HttpClient + interceptors"]
    H --> BACKEND["Backend /api/v1"]
```

### 6.3 Responsibilities by layer

| Layer | Owns | Must not do |
|---|---|---|
| Smart component / routed page | Reading route params, calling facades, navigation, triggering sync | Direct IndexedDB or raw HTTP calls, business rules duplicated from server |
| Feature facade/store | Signal state for a feature, computed views, reloading after local change events | Acting as the durable source of truth |
| Data service / repository | Local CRUD, atomic record+outbox writes, queries | UI concerns |
| Sync engine / SyncFacade | Outbox, push/pull orchestration, retry, cursor, status signals | Renders UI or mutates component state directly |
| API client | Typed HTTP calls, DTO mapping | Deciding retry policy |
| IndexedDB abstraction | Opening/upgrading DB, transactions, request→promise, typed stores | Business policy |

### 6.4 Components and lifecycle

- **Standalone components** with explicit `imports`.
- **Signal-based inputs/outputs**: `input()`, `input.required()`, `output()`, `model()`. Presentational components derive view state with `computed()`.
- **Lifecycle**:
  - `constructor`: dependency injection only; no data fetching.
  - `ngOnInit`: component-specific setup, such as reacting to a route parameter.
  - `effect()`: sparingly, for side effects that must react to signal changes. Derived state belongs in `computed()`, not in an effect that mutates other state.
  - `afterNextRender` / `afterRenderEffect`: DOM work such as focus or measurement.
  - Cleanup: `DestroyRef` + `takeUntilDestroyed()` for RxJS; effect cleanup functions.
- **Smart example**: `WorkItemPage` reads `id` from the route, loads via the facade, connects edit/save actions to the local repository, and triggers sync.
- **Presentational examples**: `WorkItemForm`, `SyncStatusBadge`, `ConflictFieldRow`, `EmptyState`. They receive data via inputs, emit intents via outputs, and have no injected app services.
- Not every component needs to be split; a simple feature can start as one smart component and extract presentational pieces when reuse or testability demands it.

### 6.5 Dependency injection

- `providedIn: 'root'` for app-wide singletons: `AuthService`, `ConnectivityService`, `SyncEngine`, `LocalDatabase`, `NetworkStatusService`.
- Feature facades are route- or component-scoped providers so their state is disposed when the feature is left.
- **Injection tokens** as seams for configuration and tests: `APP_CONFIG` (API base URL, batch limits), `CLOCK` (backoff/retry tests), `IDB_FACTORY` (fake IndexedDB in tests).
- Use `inject()` in constructors/field initialisers. Never `new HttpClient()`, never a service locator, never a concrete IndexedDB class inside a component.
- Interfaces are used for seams that matter for testing or replacement (e.g., `OutboxRepository`, `SyncApi`), not as ceremony for every class.

### 6.6 Signals vs RxJS — decision rules

| Situation | Choose | Why |
|---|---|---|
| Synchronous UI state, derived values, per-record sync state | **Signals + `computed`** | Glitch-free derived values, precise template updates, zoneless-friendly |
| Events over time, connectivity transitions, debounce/throttle, cancellation, complex async composition | **RxJS** | `debounceTime`, `switchMap`, `merge`, `exhaustMap`, etc. |
| Bridging an HTTP/observable result into UI state | `toSignal()` / `rxResource()` / `httpResource()` | Keeps UI in the signal world without manual subscriptions |
| Form state and validation | **Reactive Forms** | Explicit form model, typed forms, and RxJS interop for validation and value streams |
| Reading an observable in a template | `AsyncPipe` or `toSignal()` | Avoids manual subscription leaks |

**Bridge rules**: RxJS → Signals with `toSignal()`; Signals → RxJS with `toObservable()`. Do not subscribe to RxJS inside `effect()`. The sync engine's orchestration is written with async functions + RxJS streams; the UI reads signals.

### 6.7 State management strategy

No NgRx in v1. State is deliberately split into five layers:

| Layer | Owns | Examples |
|---|---|---|
| **Durable local database** | Source of truth for offline data | Records, base snapshots, outbox, conflicts, cursors |
| **Feature facades/stores** | In-memory projection for rendering | `WorkItemStore` (signal list, computed filters, load flags) |
| **SyncFacade** | Projection of sync health | `connection`, `syncPhase`, `pendingCount`, `conflictCount`, `lastSyncedAt`, `lastError` |
| **Component state** | Transient UI concerns | Dialog open, selected filter, edit form |
| **URL/Router** | Navigation state | `workspaceId`, `projectId`, `workItemId`, active tab |

- IndexedDB has no live queries. After a repository write commits, a `LocalChangeBus` (in-tab Subject + `BroadcastChannel`) emits a change notification. Facades listen and reload their signals. Other tabs receive the same event.
- The store is never the source of truth. If it becomes stale or is lost, it can be rebuilt from IndexedDB.
- If state complexity genuinely outgrows facades, NgRx SignalStore can be reconsidered; it is not added pre-emptively.

### 6.8 Routing, lazy loading, and guards

```text
/login                      → LoginPage (public, lazy)
/register                   → RegisterPage (public, lazy)
/w/:workspaceId             → WorkspaceShell (authGuard, workspaceGuard)
  /projects                 → ProjectListPage (lazy)
  /projects/:projectId      → ProjectDetailPage + WorkItemList (lazy)
  /work-items/:id           → WorkItemDetailPage (lazy, unsavedChangesGuard)
  /conflicts                → ConflictCenterPage (lazy; heavier UI)
  /sync                     → SyncCenterPage (lazy)
/**                         → NotFoundPage
```

- `authGuard` checks the cached local session marker (user ID and session hint), which exists offline. It does not require a valid access token, because the app must work offline. Server authorization remains the real control.
- `workspaceGuard` checks the cached workspace list.
- `unsavedChangesGuard` protects dirty forms. Once a change is saved locally (outbox committed), the form is no longer dirty.
- Route parameters are bound to component inputs with `withComponentInputBinding()`.
- **Offline deep links**: on refresh, the service worker serves the app shell, the router reads the URL, and the page loads data from IndexedDB. Stable client-generated record IDs make this work.

### 6.9 HTTP interceptors and API communication

Functional interceptors registered with `withInterceptors([...])`:

1. **`authInterceptor`**: attaches `Authorization: Bearer <access token>` from memory to all API requests except `/auth/login`, `/auth/register`, and `/auth/refresh`.
2. **`apiErrorInterceptor`**: normalises failures into typed errors. RFC 9457 `ProblemDetail` responses become `ApiError { status, code, title, detail, fields }`; network failures/timeouts become `NetworkError`. This lets the sync engine classify retryable vs permanent errors without parsing raw responses everywhere.
3. **Token refresh coordination** in `AuthService` (invoked by the interceptor or the sync engine): a 401 triggers a **single-flight** refresh. Concurrent 401s share one refresh request. On success, each original request is retried once. If refresh itself fails with 401/403, the session becomes expired; there is no retry loop. If refresh fails due to a network error, the session is not expired — the app is simply offline and will refresh later.

**Deliberate omission**: no generic "retry all failed requests" interceptor. Retrying writes must be driven by the sync engine, which knows about outbox state, backoff, and idempotency.

- API DTO types are kept separate from IndexedDB models and view models. From M3 onward, an OpenAPI snapshot is exported and TypeScript DTO types can be generated/checked in CI; hand-written local models stay explicit.
- `withCredentials` is enabled for the same-origin refresh cookie. In development, Angular's dev-server proxy puts `/api` on the same origin as the app.

### 6.10 IndexedDB abstraction

**Choice: native IndexedDB API with our own thin typed wrapper. No Dexie.**

- **Why**: the application depends on IndexedDB's transaction auto-commit, `versionchange`, `blocked`, and request lifecycle, and on atomic multi-store writes (record + outbox, data + cursor). A small in-repo wrapper keeps those mechanics explicit, avoids an extra runtime dependency, and can be tested directly in real browsers. Dexie is a mature alternative, but it would hide the transaction semantics this design relies on.
- **Core API**:
  - `LocalDatabase.open()`: opens the database at the expected schema version. `onupgradeneeded` runs step-by-step migrations keyed on `oldVersion`. `onversionchange` closes the connection and prompts the user to reload. `onblocked` is surfaced in the UI instead of silently waiting. `onerror`/`onabort` produce typed storage errors.
  - `transaction(stores, mode, callback)`: runs a callback over native IDB requests and resolves with the transaction's completion. **Rule: never `await` non-IDB promises (fetch, timers, other async functions) inside the callback.** An IndexedDB transaction auto-commits once no more requests are pending and control returns to the event loop, so an unrelated `await` can make subsequent requests fail with `TransactionInactiveError`. This is one of the most common IndexedDB bugs; tests will demonstrate it.
  - Typed repositories: `ProjectRepository`, `WorkItemRepository`, `OutboxRepository`, `ConflictRepository`, `SyncStateRepository`, `WorkspaceCacheRepository`, `MemberCacheRepository`.
- **Atomicity rule**: a local record change and its outbox/sync metadata change always happen in **one** `readwrite` transaction spanning the stores involved. For example, editing a work item touches `workItems` and `outbox` in the same transaction.
- **Migrations**: never destructive. Each version is an explicit step (v1 → v2 → v3), and migration tests verify that pending outbox entries and conflicts survive. A destructive rebuild is offered only as an explicit user action after pushing/exporting.
- **Storage pressure and errors**: `QuotaExceededError`, `VersionError`, `InvalidStateError`, `AbortError`, and `blocked` are mapped to typed errors with user guidance. The app checks `navigator.storage.estimate()` and may request `navigator.storage.persist()` to reduce the chance of eviction. Storage is still not guaranteed; frequent sync is the real protection.
- **Testing**: `fake-indexeddb` for fast logic tests; real browsers (Playwright and/or Vitest browser mode) for transaction semantics, upgrade/`versionchange`/`blocked`, multi-tab, and quota behaviour.

### 6.11 Local data model (IndexedDB stores)

| Store | Key | Purpose | Main fields / indexes |
|---|---|---|---|
| `meta` | `key` | Device/app metadata | `schemaVersion`, `installId`, `deviceId`, `clientSeq`, `activeUserId` |
| `session` | `userId` | Offline session marker + cached profile (no tokens) | `userId`, `email`, `displayName`, `sessionExpiresAtHint`, `workspacesRefreshedAt` |
| `workspaces` | `id` | Cached workspace list for offline navigation | `id`, `name`, `role`, `ownerId`, `locallyRemoved` |
| `members` | `[workspaceId, userId]` | Cached member list (display names, roles) for offline assignee selection/validation | `workspaceId`, `userId`, `displayName`, `role`; index by `workspaceId` |
| `projects` | `id` | Local project records | `id`, `workspaceId`, `data`, `base`, `baseVersion`, `syncStatus`, `updatedAtLocal`; index by workspace |
| `workItems` | `id` | Local work item records | `id`, `workspaceId`, `projectId`, `data`, `base`, `baseVersion`, `deleted`, `syncStatus`, `updatedAtLocal`; indexes by `[workspaceId, projectId]`, `[workspaceId, deleted]`, and `data.status` if needed |
| `outbox` | `operationId` | Pending/in-flight/retrying/blocked operations | `operationId`, `workspaceId`, `entityType`, `entityId`, `type`, `baseVersion`, `changedFields`, `dependsOn[]`, `clientSeq`, `attempts`, `nextAttemptAt`, `lastError`, `status`; indexes by `status`, `nextAttemptAt`, `[entityType, entityId, clientSeq]` |
| `conflicts` | `id` | Open conflicts returned by the server | `id`, `operationId`, `entityType`, `entityId`, `base`, `local`, `server`, `conflictFields`, `serverVersion`, `conflictType`, `createdAt` |
| `syncState` | `workspaceId` | Cursor/checkpoint per workspace | `workspaceId`, `cursor`, `bootstrapped`, `lastPullAt`, `lastPushAt`, `lastError`, `resyncRequired` |
| `syncRuns` | auto-increment | Bounded diagnostic history | `startedAt`, `finishedAt`, `phase`, `pushed`, `results`, `pulled`, `error` |
| `tombstones` | `[entityType, id]` | Local tombstones after delete ACK (prevents stale resurrection) | `entityType`, `id`, `version`, `deletedAt`, `workspaceId` |

**Local record shape (conceptual)**

- `data`: user-visible fields (the current local state).
- `base`: last known server snapshot for the version the pending edits are based on.
- `baseVersion`: server version of `base` (`0` for a never-synced create).
- `deleted`: local tombstone/visibility flag.
- `syncStatus`: denormalised for UI; the **source of truth is outbox + conflicts**, and status can be recomputed by a repair pass.

**Invariant**: if a record has a pending or in-flight operation, pull must not overwrite `data` or `base`. The pending operation's `baseVersion` and `changedFields` are anchored to that base. The resulting server state is delivered through the push response (merged result or conflict context), so advancing the pull cursor past skipped changes does not lose them.

### 6.12 Error handling (frontend)

| Error class | Examples | UI behaviour |
|---|---|---|
| Validation | Required field, max length, bad date | Field-level messages; nothing written |
| Storage | Quota exceeded, DB blocked/version error | Persistent, explicit banner with recovery guidance; never silently drop data |
| Network / offline | Fetch failure, timeout, 5xx, 429 | Record stays Pending/Retrying; sync run schedules backoff; local work continues |
| Authentication | 401 after refresh fails, refresh expired | Local work continues; banner "Sign in again to sync"; queue preserved |
| Authorization | 403 membership removed, device revoked | Stop syncing the workspace/device; explain; purge local data for a workspace the user can no longer access |
| Conflict | Per-operation `CONFLICT` | Record shows Conflict; resolver opens with base/local/server |
| Permanent rejection | 422 business rule, schema violation | `Failed` status; user can edit/resubmit or discard; visible in Sync Center |
| Protocol | Unsupported protocol version, `RESYNC_REQUIRED` | Prompt app update, or automatic resync after pushing pending work (when safe) |

- **Rule**: errors never delete local data automatically. Deletion requires explicit confirmation, and if pending work exists, an export option.
- Messages say what happened and what the user can do; never just "Something went wrong".

### 6.13 Forms and validation

- Typed Reactive Forms (`FormGroup<{ title: FormControl<string>; ... }>`), non-nullable controls by default.
- Validators cover rules that can be checked offline: required/trimmed, max length, enum membership, valid date, assignee is a cached workspace member, project exists locally.
- **Offline-first validation rule**: do not put server-only uniqueness constraints on synced user-editable fields (for example, project names are not globally unique). If a business rule requires uniqueness, it must be checkable offline or be turned into a sync-time conflict with a clear resolution path.
- Form submission writes the local record and outbox operation through the same code path online and offline. On success the UI says "Saved on this device • Pending sync".
- Permanent server rejections are attached to the record and shown in the record detail and Sync Center as field errors.
- Angular 22's Signal Forms are evaluated in a separate comparison note (M6); the core implementation uses Reactive Forms.

### 6.14 Loading and synchronization indicators

- **Per-record badge**: Synced / Pending / Blocked / Conflict / Failed, with a short reason on hover/focus.
- **Global banner**: "Offline — changes are saved on this device", "Online — syncing…", "Sync paused — retrying in 8s", "Sign in again to sync".
- **Sync Center**: last successful sync, current phase, pending counts by state, next retry countdown, failed operations with reasons, open conflicts, recent runs, "Sync now", diagnostics.
- No fake spinners for local saves. Sync activity is shown separately from save confirmation.
- Accessibility: state changes are announced in an `aria-live="polite"` region; status is never conveyed by colour alone.

### 6.15 Change detection and rendering

- The app is **zoneless**; new components default to **OnPush** in Angular 22.
- Signal writes notify the template. When an RxJS event must change UI, either bridge it with `toSignal()`/`AsyncPipe` or update a signal in the store.
- **Common mistakes**:
  - Mutating arrays/objects in place and expecting change detection (signal equality sees no change) → immutable updates / `update()`.
  - Updating state from third-party or timer callbacks without writing a signal → invisible to zoneless CD.
  - Expensive work in templates or un-memoised getters → `computed()`.
  - Adding Zone.js-dependent libraries unknowingly → keep dependencies minimal and verify.

### 6.16 PWA and service worker strategy

- `@angular/service-worker` + `ngsw-config.json`:
  - `assetGroups`: app shell (`index.html`, JS/CSS bundles, icons, manifest) prefetched; optional lazy asset group for fonts/images.
  - **Never cache `/api/**` in the service worker.** Data sync belongs to IndexedDB + the sync engine. Caching API responses creates a second, stale data source of truth.
  - `navigationUrls`: deep links fall back to `index.html` offline.
- **Update flow**: listen to `SwUpdate.versionUpdates`, show "New version available". Do not force a reload during a sync run or while a form is dirty. Activation may trigger IndexedDB migrations; the update flow and local schema are designed together (§8.14, §15.3).
- **No Background Sync API dependency**: sync runs only while the app is open. Closing the tab pauses syncing; reopening resumes. This is simpler and predictable.
- The first load (and first login) requires connectivity. After installation, the app launches offline.
- HTTPS or localhost is required for service workers; the app includes a manifest, icons, theme colour, standalone display, and safe-area handling.
- Because Angular's built-in SW is in limited-feature maintenance mode, all PWA interaction is isolated behind `PwaUpdateService`; a custom service worker/Workbox can replace it later without touching sync code.

### 6.17 Frontend performance

- OnPush + zoneless + signals; `@defer` and lazy routes for the Sync Center, conflict resolver, and heavy dialogs.
- Local queries use indexes and cursor pagination; never load all records into memory just to filter. Consider CDK virtual scrolling for long lists.
- Bundle budgets in `angular.json`, enforced in CI; route-level lazy loading; measured preloading strategy.
- Inline SVG icons instead of heavy icon fonts; `font-display: swap`; minimal external assets.
- Measure before optimising: Lighthouse, Chrome Performance panel, and timing marks surfaced in Sync Center (sync duration, page apply time).

### 6.18 Frontend security

- **XSS**: Angular interpolation and bindings escape by default. Never bind user content with `innerHTML`; never call `DomSanitizer.bypassSecurityTrust*` without a documented reason. Production nginx sends a restrictive CSP (`default-src 'self'`, `script-src 'self'`, `connect-src 'self'`, `img-src 'self' data:`, `object-src 'none'`, `frame-ancestors 'none'`), tuned in M8 for Angular's generated output.
- **Tokens**: access token in memory only; refresh token in an HttpOnly, Secure, SameSite=Lax cookie; nothing token-like in localStorage/sessionStorage.
- **CSRF**: cookie-authenticated endpoints (`/auth/refresh`, `/auth/logout`) are protected by Spring Security's CSRF double-submit cookie, with Angular sending `X-XSRF-TOKEN`. Bearer-token endpoints do not rely on cookies and are not CSRF targets. Same-origin deployment and SameSite add defence in depth.
- **IndexedDB**: any script of the same origin can read it, so XSS is equivalent to local data exposure. Never store passwords, tokens, or secrets locally. Minimise stored data. Logout clears local data after warning about pending changes. Session/data is namespaced by user.
- **Supply chain**: lockfiles, `npm audit` in CI, minimal dependency count, review before adding a package.

### 6.19 Accessibility, responsive design, and UI/UX

- **Accessibility**: semantic HTML first; full keyboard operation; visible focus; native `<dialog>` (or CDK Dialog) with focus trap, Escape, and focus restore; labels and `aria-describedby` for errors; heading hierarchy; touch targets ≥ 44 px; contrast ≥ 4.5:1; `prefers-reduced-motion`; `aria-live` for sync status.
- **Responsive design**: mobile-first CSS; Grid/Flexbox; design tokens via CSS custom properties (colour, spacing, radius, typography, elevation); container queries where useful; breakpoints compact (< 600 px), medium (600–1024 px), expanded (> 1024 px); thumb-friendly primary actions for field use.
- **UI/UX principles**:
  - Always make offline state and data location clear ("saved on this device, waiting to sync").
  - Show sync status consistently in list, detail, and form.
  - The **conflict resolver** is the highest-stakes UI: side-by-side base/local/server, highlight only differing fields, show who/when/which device changed what, never pre-select a winner, preview before saving.
  - Design empty, loading, error, and offline states explicitly.

---

## 7. Backend architecture

### 7.1 Modular monolith structure

Packages by **business module**, with layers inside each module:

```text
com.fieldsync
├── FieldSyncApplication
├── common/            error handling (ProblemDetail), clocks, ids, web/observability config
├── auth/              users, credentials, JWT issuing, refresh tokens, devices
│   ├── api/           controllers + request/response records
│   ├── application/   AuthService, TokenService, DeviceService (transaction boundaries)
│   ├── domain/        User, RefreshToken, Device entities + rules
│   └── infrastructure/ JPA repositories, token encoder/decoder, password encoder
├── workspace/         Workspace, WorkspaceMember, access policy, membership rules
├── project/           Project entity, ProjectSyncHandler, ProjectService
├── workitem/          WorkItem entity, WorkItemSyncHandler, WorkItemService, policies
└── sync/              protocol, orchestration, merge, conflicts, ledger, change feed
    ├── api/           SyncController, DTO records
    ├── application/   PushService, PullService, ConflictResolutionService, SyncStreamService
    ├── merge/         FieldDiff, ThreeWayMerge (pure), MergeResult, ConflictClassifier
    ├── domain/        SyncOperation, SyncConflict, RecordRevision, ChangeLogEntry, SyncStream
    └── infrastructure/ repositories, handler registry, JSON mapping
```

- **Module boundary**: the `sync` module does not know other modules' JPA repositories. Each synced domain module implements a `SyncEntityHandler` contract (load a snapshot, validate fields, apply merged fields, delete, restore, map to/from wire representation). `sync` orchestrates through that contract.
- **ArchUnit tests** enforce dependency rules (no direct `api → infrastructure` calls, no `sync → workitem` internals, no cyclic module dependencies).
- Spring Modulith is not added in v1; package structure + ArchUnit is enough. It can be reconsidered if event externalisation or documentation generation becomes useful.

### 7.2 Controllers

- Thin: bind/validate the request envelope, obtain the authenticated user and device, delegate to an application service, return a response DTO. No business logic, no transactions.
- Constructor injection only. Request DTOs are Java records with Jakarta Validation for envelope-level rules (size limits, required headers, protocol version, pagination bounds).
- Per-operation semantic validation belongs to the sync application layer and is returned as a per-operation result, not as a whole-batch 400.
- Device context comes from `X-Device-Id` (or an equivalent header), verified against the JWT subject and the `devices` table.

### 7.3 Application services and transaction boundaries

- One use case = one service method; `@Transactional` lives at the service layer, never on controllers or repositories.
- **Push transaction model**: an entire HTTP request is *not* one transaction. Each operation is processed in its **own transaction** (`REQUIRES_NEW` through a separate bean or `TransactionTemplate`), so one conflict/rejection does not roll back the others and partial success is real.
- **Spring proxy pitfall**: calling a `@Transactional(REQUIRES_NEW)` method from another method of the same bean (`this.processOperation()`) bypasses the proxy and silently runs in the caller's transaction. The per-operation processor is therefore a separate bean (`SyncOperationProcessor`) invoked by `PushService`. M3 demonstrates this with a test.
- **OSIV disabled** (`spring.jpa.open-in-view=false`). Lazy loading is resolved inside service transactions; controllers and Jackson never trigger lazy loads.
- Mapping between entities, snapshots, and DTOs is explicit manual code at first (no MapStruct), so field changes are visible in review. Entities never leave the service/API boundary.

### 7.4 Domain model and JPA entities

Entities: `User`, `RefreshToken`, `Device`, `Workspace`, `WorkspaceMember`, `Project`, `WorkItem`, `SyncStream`, `RecordRevision`, `ChangeLogEntry`, `SyncOperation`, `SyncConflict`, `AuditEvent` (schema in §9).

- Plain Java classes; **no Lombok for entities**. `equals/hashCode`, lazy proxies, and generated code make JPA behaviour harder to reason about. State changes go through intention-revealing methods (`rename`, `applyMergedFields`, `markDeleted`); not every field gets a public setter.
- DTOs are records; entities are mutable classes with invariants.
- Enums use `@Enumerated(EnumType.STRING)` and are backed by database CHECK constraints.
- Time: `Instant` (UTC → `timestamptz`) and `LocalDate` for due dates. Inject `Clock` for testability. Ordering never depends on these timestamps.
- IDs: domain records (projects, work items, operations) are client-generated UUIDs; users, devices, tokens, conflicts, audit rows are server-generated.

**Hibernate persistence context — the M3 deep dive**

- The persistence context is Hibernate's first-level cache and identity map for a transaction: one managed instance per `(entity type, id)`. Dirty checking compares managed entities against their loaded snapshot at flush time.
- Lifecycle: `persist` schedules an INSERT; `find`/`getReference` loads and manages; mutating a managed entity schedules an UPDATE on flush; `remove` schedules a DELETE. `detach`/`clear`/`close` ends management; detached changes are not tracked.
- Flush vs commit: `FlushModeType.AUTO` flushes before queries that touch relevant tables and before commit. `saveAndFlush` forces a flush so the version increment and constraints are observed immediately, but **flush is not commit** — a later commit can still fail. Our per-operation transaction deliberately flushes before writing revisions/change logs so it can use the new `version`, then commits all of it atomically.
- Loading: `@ManyToOne` defaults to EAGER and `@OneToMany` to LAZY. We declare fetch plans explicitly (`LAZY` + fetch joins/`@EntityGraph`) and verify SQL counts. With OSIV off, accidental lazy access fails loudly instead of silently issuing queries in the view layer.
- Bulk updates (`@Modifying` queries) bypass the persistence context and do not automatically increment `@Version`; stale managed entities and version drift are demonstrated in a test. We avoid bulk updates on synced entities; every change goes through the versioned aggregate.
- **How sync uses it**: inside one operation's transaction, load the entity (or determine absence), compare versions, load the base revision, merge, mutate the managed entity, flush to get version `n+1`, insert revision + change_log + ledger + audit, then commit. SQL logging shows exactly when each statement is emitted.

### 7.5 Repositories

- Spring Data JPA for standard lookups; JPQL/`@Query` for specific fetch plans.
- No business logic in repositories. Fetch plans are explicit in query methods.
- `SyncStreamRepository.lockStream(workspaceId)` uses `SELECT ... FOR UPDATE` to acquire the per-workspace serialisation lock.
- Native SQL is reserved for PostgreSQL-specific features (JSONB, `RETURNING`, `FOR UPDATE`) and kept behind repository methods with integration tests against real PostgreSQL.

### 7.6 DTOs, validation, and mapping

- Envelope validation: `@Valid`, maximum operations per push, maximum pull limit, protocol version, device header presence, UUID formats.
- Per-operation validation: the entity handler validates the final snapshot (not just incoming fields). Failures become a `REJECTED` result with a code, message, and field; the operation is recorded as terminal in the ledger so retries return the same rejection.
- Unknown JSON properties are tolerated for additive evolution. Unknown operation types or enum values are handled explicitly (per-op `REJECTED`/`UNSUPPORTED`, or graceful display on the client), not crashed on.
- Validation happens on the server even though the client validates offline; the client's checks are UX, not security.
- DTOs for sync are deliberately independent from JPA entities; mapping is manual and tested.

### 7.7 Exception handling and error format

- `@RestControllerAdvice` returns RFC 9457 **Problem Details** for request-level errors (auth, validation, access, protocol, stale resolution).
- Error catalogue (examples): `AUTH_INVALID_CREDENTIALS`, `AUTH_TOKEN_EXPIRED`, `AUTH_REFRESH_REUSED`, `AUTH_DEVICE_REVOKED`, `VALIDATION_FAILED`, `UNSUPPORTED_PROTOCOL_VERSION`, `IDEMPOTENCY_KEY_REUSE`, `WORKSPACE_ACCESS_DENIED`, `WORKSPACE_MEMBER_HAS_ASSIGNMENTS`, `RESYNC_REQUIRED`, `CONFLICT_RESOLUTION_STALE`, `INTERNAL_ERROR`.
- Per-operation outcomes inside a 200 push response: `APPLIED`, `MERGED`, `CONFLICT`, `REJECTED`, `RETRY`.
- Stack traces never reach clients. Logs include correlation IDs and error codes.

### 7.8 Security (overview; details in §13)

- Spring Security 7 stateless resource server validating self-issued JWTs (issuer, audience, expiry, signature). Auth endpoints are public; everything else requires authentication.
- Passwords hashed with Argon2id (`Argon2PasswordEncoder` + BouncyCastle). Password hashes and raw tokens are never logged.
- Refresh tokens are opaque 256-bit random values stored only as SHA-256 hashes, delivered in an HttpOnly cookie, rotated on every use, with reuse detection revoking the whole token family.
- Device verification: JWT `did` claim plus an active `devices` row. Revoked devices are rejected at refresh and sync.
- Workspace authorization is centralised in a `WorkspaceAccessPolicy` called by every relevant application service. The workspace ID comes from the verified URL path, never from an untrusted request body.
- Secrets come from environment variables/secrets; nothing sensitive is committed. Local dev keys are generated and git-ignored.

### 7.9 Transactions, isolation, and concurrency control

| Mechanism | Where | Problem it solves | Trade-off |
|---|---|---|---|
| `@Transactional` per use case / per operation | Application services, `SyncOperationProcessor` | Atomicity across entity + revision + change_log + ledger + audit | One transaction per op means more round trips; no whole-batch atomicity (intentional) |
| `READ COMMITTED` (PostgreSQL default) | Normal transactions | Good concurrency; our reads do not need serialisable snapshots | Cursor correctness depends on the sequence-allocation rule, not on isolation level |
| Optimistic locking (`@Version`) | `Project`, `WorkItem` | Prevents lost updates at the database level; enforces the version invariant | Requires handling `OptimisticLockException` with re-read/retry |
| Pessimistic lock (`SELECT ... FOR UPDATE` on `sync_streams`) | Sync mutation path | Serialises writes per workspace and makes commit order equal `seq` order | Limits write throughput per workspace; lock hold time must stay short |
| Idempotency ledger (`sync_operations` PK) | Push and resolve | Makes duplicate delivery have one effect | Unique-violation race must be handled |
| Database constraints | FKs, CHECKs, partial unique indexes, NOT NULL | Protects integrity even when application code is wrong | Constraint errors must be translated to clear API errors |

**Lock ordering**: every sync mutation acquires the workspace stream row lock first, then touches entity/revision/change_log/ledger/audit. A consistent order avoids deadlocks among sync writers. Optimistic-lock and lock-timeout failures are retried a bounded number of times in a new transaction outside the failed one.

### 7.10 Audit logging and observability

- **Structured logs** (JSON/ECS) with MDC keys: `traceId`, `workspaceId`, `deviceId`, `operationId`, `entityType`, `entityId`, `result`. Never log record content, tokens, or passwords.
- **Audit table** (`audit_events`): registration, login success/failure, refresh reuse detection, device register/revoke, workspace member add/remove, conflict created/resolved, record delete. Data-change history itself lives in `record_revisions` + `change_log`.
- **Metrics** with Micrometer: `sync.push.operations{result}`, `sync.push.batch.size`, `sync.push.duration`, `sync.pull.pages`, `sync.pull.changes`, `sync.conflicts.open`, `sync.retries`, `sync.stream.lock.wait`. Never use unbounded labels such as `operationId` on metrics (use logs/traces for that).
- **Actuator**: health (liveness/readiness), info, metrics; management endpoints restricted and not publicly exposed.
- **Tracing** (optional in M9): Micrometer Tracing/OpenTelemetry for trace correlation. A Prometheus/Grafana stack is optional and not part of the default Compose.

### 7.11 Flyway and schema management

- `spring.jpa.hibernate.ddl-auto=validate`; only Flyway changes the schema.
- Migrations: `V1__baseline.sql`, `V2__auth_devices.sql`, `V3__workspace_project_workitem.sql`, `V4__sync_core.sql`, ...; repeatable migrations only for views/functions if ever needed.
- **Expand–contract** for breaking schema changes: add nullable columns and dual-write/read, backfill, wait until old clients are gone, then drop in a later migration.
- Every migration is tested on real PostgreSQL via Testcontainers from an empty database and as an upgrade from the previous version. Hibernate `validate` runs in CI.
- PostgreSQL-specific features (JSONB, partial indexes, `FOR UPDATE`, CHECK constraints) are tested against PostgreSQL; H2 is never used as a substitute because it does not reproduce the semantics we rely on.

---

## 8. Synchronization architecture (core)

> This is the heart of the project. While reading, focus on **which invariant each mechanism protects**.

### 8.1 Offline-first vs local-first vs traditional online applications

| | Traditional online app | **Offline-first (this project)** | Local-first |
|---|---|---|---|
| Source of truth | Server | Server is authoritative; the local replica is a durable working copy | Local replica is primary; sync is a background replication feature |
| Network failure | Reads may use a cache; writes fail | App keeps working; changes queue and sync later | App keeps working; designed to work well even without a server (often peer-to-peer, often CRDTs) |
| Multi-user coordination | Server decides immediately | Server decides versions and conflicts | Often decentralised/CRDT; no central authority required |
| Typical examples | CRUD dashboard | Field service app, note app with sync | Local-first collaborative editors, personal knowledge tools |
| Main challenge | Availability | Durable queue, idempotency, conflict handling, convergence | Distributed merge semantics, encryption, peer sync |

**Our position**: the data-access experience is local-first (read/write local DB first), but merge authority is server-side. Call it **"offline-first with server-authoritative synchronization."** v1 does not use CRDTs/OT: these record fields are handled well by atomic field-level three-way merge plus manual resolution, while CRDTs would add metadata and complexity we do not need here.

### 8.2 Invariants (breaking these means bugs)

| # | Invariant |
|---|---|
| I1 | Every operation has a globally unique `operationId` (UUID) and has **at most one effect** on the server. |
| I2 | Once an operation has been attempted, its payload, `baseVersion`, and type are **immutable**. Further edits create new operations. |
| I3 | A record's server `version` increases by exactly 1 per committed change. Versions and revision snapshots are immutable. |
| I4 | A workspace stream's `seq` is allocated so that **`seq` order equals commit order**. A cursor therefore cannot skip a change that commits later with a lower seq. |
| I5 | The client advances a cursor only in the **same IndexedDB transaction** that applies the page's data. |
| I6 | Local record mutation and outbox enqueue happen in the **same IndexedDB transaction**. |
| I7 | Pull never overwrites a record that has a pending or in-flight operation. The latest server state arrives via the push result or conflict context. |
| I8 | Deletes are tombstones (with a new version) and incremental pull returns them. |
| I9 | Sync ordering never uses timestamps. Timestamps are for display and audit only. |
| I10 | Only one sync run executes at a time (Web Lock + in-memory mutex), across tabs and triggers. |
| I11 | If the base revision is unavailable, the server does not guess with LWW; it returns a conflict/resync outcome. |
| I12 | Authorization is enforced by the server on every request; client guards are UX only. |

### 8.3 Protocol overview

**Two sync endpoints plus one resolution endpoint** (all under `/api/v1/workspaces/{workspaceId}/sync`):

- `POST .../push` — send a batch of operations, receive one result per operation.
- `GET  .../pull?cursor=...&limit=...` — receive changes, `nextCursor`, and `hasMore`.
- `POST .../conflicts/{conflictId}/resolve` — apply the user's conflict decision.

**Push request (shape)**

```json
{
  "operations": [
    {
      "operationId": "a1b2c3d4-...",
      "clientSeq": 42,
      "entityType": "WORK_ITEM",
      "entityId": "9f0e...",
      "type": "UPDATE",
      "baseVersion": 3,
      "clientTimestamp": "2026-12-22T10:15:30Z",
      "changedFields": {
        "title": "Check pump pressure",
        "status": "IN_PROGRESS"
      }
    }
  ]
}
```

- Identity and versioning travel in headers, not the body: `X-Device-Id` identifies the registered device, and `X-Sync-Protocol-Version: 1` carries the sync protocol version (so GET pull works without a body). Response bodies echo `protocolVersion`.
- `clientTimestamp` is diagnostic only; it is never used for merge or ordering.
- CREATE carries all fields; UPDATE carries `changedFields` (including explicit `null` values for clearing nullable fields); DELETE carries no fields.
- The server validates the client's claimed field changes against the base revision rather than trusting the diff blindly.

**Push response (shape)**

```json
{
  "protocolVersion": 1,
  "serverTime": "2026-12-22T10:15:31Z",
  "results": [
    {
      "operationId": "a1b2c3d4-...",
      "outcome": "MERGED",
      "entityType": "WORK_ITEM",
      "entityId": "9f0e...",
      "version": 5,
      "record": { "id": "9f0e...", "title": "Check pump pressure", "status": "IN_PROGRESS", "version": 5 }
    },
    {
      "operationId": "b2c3d4e5-...",
      "outcome": "CONFLICT",
      "conflictId": "c3d4e5f6-...",
      "conflictType": "FIELD_UPDATE",
      "conflictFields": ["description"],
      "base": { "...": "snapshot at baseVersion" },
      "local": { "...": "client's intended values for changed fields" },
      "server": { "...": "current server snapshot", "version": 7 }
    }
  ]
}
```

**Pull response (shape)**

```json
{
  "protocolVersion": 1,
  "changes": [
    { "entityType": "PROJECT", "id": "p1...", "version": 4, "deleted": false, "data": { "...": "..." }, "updatedAt": "..." },
    { "entityType": "WORK_ITEM", "id": "w9...", "version": 9, "deleted": true, "deletedAt": "..." }
  ],
  "nextCursor": "eyJzZXEiOjEyMzQ1fQ==",
  "hasMore": true
}
```

- `nextCursor` is an opaque, server-generated string (e.g., base64url of `{seq}` plus a checksum), bound to the workspace/user. The client stores and returns it verbatim.
- Pull returns the entity's **current snapshot**, not the snapshot as of each log entry. Duplicates and newer states may therefore appear; the client applies them idempotently and ignores anything not newer than its base. This is safe because applying a snapshot is an idempotent upsert.

### 8.4 Sync data model — server, wire, client

| Concept | Server | Wire | Client |
|---|---|---|---|
| Record current state | `projects` / `work_items` rows + `version` | `record` / `data` + `version` | `data`, `base`, `baseVersion` |
| History | `record_revisions` (entity, version → JSONB snapshot) | conflict `base` snapshot | `base` snapshot |
| Change feed | `change_log` + `sync_streams.last_change_seq` | `nextCursor` | `syncState.cursor` |
| Operation identity | `sync_operations.operation_id` PK + request hash + cached result | `operationId` | `outbox.operationId` |
| Conflict | `sync_conflicts` row (`OPEN`/`RESOLVED`) | conflict result | `conflicts` store + record status |
| Delete | `deleted_at`/`deleted_by` + tombstone revision | `{ deleted: true }` | local deleted flag / `tombstones` store |

### 8.5 Push lifecycle (server side)

```mermaid
sequenceDiagram
    autonumber
    participant C as Sync Engine (browser)
    participant A as SyncController
    participant P as SyncOperationProcessor (one TX per op)
    participant DB as PostgreSQL

    C->>A: POST /workspaces/{ws}/sync/push (batch <= 25)
    A->>A: Authenticate, check device, workspace membership, X-Sync-Protocol-Version
    loop each operation in clientSeq order
        A->>P: process(workspaceId, deviceId, op)
        P->>DB: BEGIN — check sync_operations ledger (opId)
        alt already processed
            P-->>A: stored result (or IDEMPOTENCY_KEY_REUSE)
        else new operation
            P->>DB: SELECT ... FOR UPDATE on sync_streams[ws]
            P->>DB: Re-check ledger after acquiring lock
            P->>DB: Load current entity + record_revisions(baseVersion)
            P->>P: Validate fields, classify, three-way merge
            alt applied or merged
                P->>DB: Update entity (version + 1), insert revision, change_log, ledger, audit
            else conflict
                P->>DB: Insert sync_conflicts + ledger(CONFLICT, cached response)
            else rejected
                P->>DB: Insert ledger(REJECTED) only
            end
            P->>DB: COMMIT (stream lock released)
            P-->>A: per-op result
        end
    end
    A-->>C: 200 { results: [...] }
    Note over C: Apply all results in one IndexedDB TX, then pull
```

1. Envelope checks (auth, device, workspace, protocol) fail the whole request with 4xx.
2. Each operation is processed in its **own transaction**; one outcome does not roll back the others.
3. The ledger is checked before locking (fast path), then **checked again after acquiring the stream lock** so concurrent duplicates observe the first result.
4. Locking the stream row serialises sync mutations within a workspace and makes `seq` order equal commit order.
5. The ledger row, entity change, revision, change log entry, and audit row are committed atomically. If the process crashes before replying, a retry finds the ledger entry and returns the cached result instead of applying again.

### 8.6 Conflict detection and three-way merge

**Inputs**: `base` (revision at `baseVersion`), `local` (the client's intended changes), `server` (current revision, with `version > baseVersion`).

**Algorithm (conceptual)**

1. If `baseVersion == current.version`, there is no conflict; apply the operation directly and set the new version to `current.version + 1`.
2. If `baseVersion < current.version`, load `base` from `record_revisions`. If it is unavailable, return a `BASE_UNAVAILABLE` conflict/resync outcome; never guess.
3. Compute `localDiff` (base → local) and `serverDiff` (base → server) per field. An explicit `null` in local changes is a value, not "unchanged".
4. For each field:
   - changed locally, unchanged on server → take local;
   - unchanged locally, changed on server → take server;
   - both changed to the same value → take it;
   - both changed to different values → **field conflict**;
   - fields outside the allowed set for the entity or operation type → reject.
5. If there are no true conflicts, validate the merged snapshot, apply it to the entity (new version), append revision + change log, and return the final snapshot.
6. If there are true conflicts, **write nothing to the entity**. Store a conflict record containing base/local/server snapshots, conflict fields, conflict type, and the server version. The entity changes only when the user submits a valid resolution.

**Field truth table**

| Base | Local (changed) | Server (changed) | Result |
|---|---|---|---|
| A | B | A | B |
| A | A | C | C |
| A | B | B | B |
| A | B | C | **CONFLICT** — user decides |
| A | `null` (explicit) | A | `null` |
| A | `null` | C | **CONFLICT** |

**Why field-level three-way merge**

- Whole-record LWW/server-wins/client-wins would discard one person's unrelated work. If Device A edits `title` and Device B edits `status`, both changes should survive.
- The base snapshot is what lets us say which side changed which field. Without it, version mismatch only proves "something changed", not what to keep.
- Trade-offs: we must store revision history, payloads are larger, and the algorithm needs thorough tests. For business data that must not be silently lost, it is worth it.

### 8.7 Conflict resolution strategies compared

| Strategy | How it works | Pros | Cons | When appropriate |
|---|---|---|---|---|
| **Last Write Wins (client timestamp)** | Keep the value with the latest client timestamp | Simple | Client clocks are skewed or wrong; silently loses data; no causality | Avoid for business data |
| **Last Write Wins (server receive order)** | Keep whichever request the server saw last | Simple and deterministic | A long offline edit that arrives later can overwrite newer intentional work; silent loss | Trivial/derived fields only (`lastViewedAt` etc.) |
| **Server Wins** | Discard local changes on version mismatch | Safe, simple | All offline work is lost; demoralising for field users | Authoritative server-managed flags |
| **Client Wins** | Overwrite the server with local state | Offline work never lost | Destroys other devices' updates; bad for shared data | Single-user single-writer fields (personal drafts) |
| **Version-based detection** | Reject when versions differ | Prevents lost updates; simple | Detection only; says nothing about what to keep | Foundational — used here |
| **Manual resolution** | User compares base/local/server and chooses | Best preservation of intent; no silent loss | Interrupts the user; needs careful UI | True conflicts in high-value data |
| **Field-level three-way merge** | Compare per-field diffs from base | Auto-merges non-overlapping edits; isolates conflicts to the exact field | Needs history, algorithm, validation | **Our default**, combined with manual resolution |

**Recommendation for this project**: field-level three-way merge automatically; manual online resolution for true field conflicts and delete/update conflicts. Client clocks are never given authority.

**Conflict resolution flow**

```mermaid
flowchart TD
    A["User opens conflict from Sync Center or record banner"] --> B["Client shows base · local · server<br/>differing fields highlighted"]
    B --> C{"Conflict type"}
    C -- "FIELD_UPDATE" --> D["Per-field choice:<br/>use local / use server / edit manually"]
    C -- "DELETE_UPDATE<br/>(local delete vs server edit)" --> E["Choose: delete anyway<br/>or keep server version"]
    C -- "UPDATE_DELETE<br/>(local edit vs server delete)" --> F["Choose: restore with my values<br/>or accept deletion"]
    D --> G["User confirms final values"]
    E --> G
    F --> G
    G --> H["POST .../sync/conflicts/{id}/resolve<br/>resolutionId + expectedEntityVersion + action"]
    H --> I{"Server: conflict OPEN<br/>and version still matches?"}
    I -- "No (stale)" --> J["409 STALE_RESOLUTION<br/>with latest server snapshot"]
    J --> K["Client refreshes resolver:<br/>local unchanged, server updated"] --> B
    I -- Yes --> L["One TX: entity version + 1, revision,<br/>change_log, ledger(RESOLVE), conflict RESOLVED, audit"]
    L --> M["200 with final record + version"]
    M --> N["Client TX: update record base/data,<br/>remove conflict + original op"]
    N --> O["Other devices catch up via pull<br/>(new change_log entry)"]
    I -- "Duplicate resolutionId" --> P["Return stored resolution result"]
```

- Resolution is **online-only**: a conflict is detected by the server, so an offline client cannot know about it. While a record has an open conflict, editing it means opening the resolver; "edit manually" inside the resolver allows free-form final values.
- Resolution is idempotent via `resolutionId` (recorded in the ledger with type `RESOLVE`). If the response is lost, retrying returns the stored result; if the ledger entry is missing but the conflict is already `RESOLVED`, the stored resolution is returned.
- The conflict's server snapshot is returned in the resolution response or in the 409 stale response, so the client gets fresh state without a separate pull.
- A successful resolution appends a new change_log entry; other devices learn about it through normal incremental pull.

### 8.8 Pull, change feed, and cursor correctness

**Server transaction protocol for mutations**

1. Lock the workspace row in `sync_streams` with `SELECT ... FOR UPDATE`.
2. Only if the operation actually changes state: `UPDATE sync_streams SET last_change_seq = last_change_seq + 1 RETURNING last_change_seq` to allocate `seq`.
3. In the same transaction write entity update, `record_revisions` insert, `change_log` insert, `sync_operations` insert, and audit insert; then commit. The lock is held until commit.

**Why `seq` order equals commit order**

- Transaction A locks the stream row and allocates `seq = 10`. Transaction B blocks on the same row. A commits; only then can B allocate `seq = 11`. Therefore B's change (11) can never become visible before A's change (10).
- A reader doing `seq > 10` can therefore never see 11 while missing 10; a later-committing lower seq cannot appear after the cursor passed it.
- **Common bug**: using `BIGSERIAL`/`IDENTITY` as the change sequence gives allocation order, not commit order. Transaction with seq 10 may commit after seq 11; a reader at cursor 11 (or 10) can permanently miss seq 10. This project explicitly avoids that.
- **Trade-off**: sync writes within one workspace serialise, which caps write throughput per workspace. If that becomes a bottleneck, alternatives include: (a) CDC/streaming replication using commit LSN, (b) snapshot-based cursors using PostgreSQL visibility (`pg_snapshot`/`xmin`), (c) sharding streams per entity group with relaxed cross-entity ordering, (d) transaction IDs with a safety window. M7 includes a lesson on these trade-offs.

**Bootstrap vs incremental**

- **Bootstrap** (no cursor yet for the workspace): the server fixes a **bootstrap high-water mark** `H0 = sync_streams.last_change_seq` at the start and pages through **live** current records with `last_change_seq <= H0`, ordered by `last_change_seq` (tombstones are not sent). Pagination uses a bootstrap position `afterSeq` inside the opaque cursor. When the last page is returned, `nextCursor` becomes an **incremental cursor at `H0`**.
  - *Why the fixed watermark matters*: suppose record X is sent live in page 1, then deleted at seq 50 while pages 2–3 are still being read. If bootstrap finished by setting the cursor to the latest stream position (say 50), the tombstone at seq 50 would never be delivered and X would resurrect on the new device. By finishing at `H0` instead, every change committed after `H0` — including that tombstone and changes to records that moved beyond `H0` during bootstrap — is delivered by the following incremental pulls. Rows changed after `H0` may also appear in bootstrap with newer snapshots; the repeated delivery in incremental pull is harmless because the client applies snapshots idempotently.
- **Incremental** (cursor at `H0` or later, after bootstrap completed): page through `change_log` where `seq > cursor`, resolve each entry to the entity's **current snapshot** (including tombstones), and return it. Duplicate snapshots are allowed; the client applies them idempotently.
- **Cursor encoding**: `nextCursor` is opaque and carries its own mode (`bootstrap` with `afterSeq`/`H0`, or `incremental` with `seq`), so a stateless server can resume an interrupted bootstrap correctly without extra client parameters.
- **Pagination**: `limit` default 100, maximum 200, with `hasMore`. The client applies each page and its returned cursor in one transaction. A sync run processes a bounded number of pages (e.g., 20), then schedules another run if more remain, so a huge bootstrap cannot monopolise a tab or a request.
- **Stale cursor**: a production system may prune `change_log`. If `cursor < min_available_seq`, the server returns `RESYNC_REQUIRED` (HTTP 410 or 409 with code). The client pushes/resolves pending work, then drops the cursor and bootstraps. v1 does not prune the log, but the mechanism and tests exist.

**What pull is not**: pull returns current snapshots, not historical states. That is sufficient for sync (latest state + version); history-based queries, undo, or time travel would need a separate design.

### 8.9 Offline operation lifecycle

```mermaid
stateDiagram-v2
    [*] --> UNATTEMPTED: user saves (record + outbox in one TX)
    UNATTEMPTED --> UNATTEMPTED: coalesce later edit (attempts = 0)
    UNATTEMPTED --> PENDING: sync marks attempts > 0 before sending
    PENDING --> IN_FLIGHT: batch sent
    IN_FLIGHT --> DONE: APPLIED / MERGED
    IN_FLIGHT --> CONFLICT: server returns CONFLICT
    IN_FLIGHT --> BLOCKED: dependency not yet DONE
    IN_FLIGHT --> PENDING: retryable error / unknown outcome (backoff)
    IN_FLIGHT --> FAILED_PERMANENT: REJECTED
    CONFLICT --> RESOLVING: user submits resolution
    RESOLVING --> DONE: resolution applied
    RESOLVING --> CONFLICT: stale resolution re-presented
    BLOCKED --> PENDING: dependency DONE
    BLOCKED --> FAILED_PERMANENT: dependency permanently failed
    DONE --> [*]: removed from outbox (result folded into base)
    FAILED_PERMANENT --> UNATTEMPTED: user edits and resubmits (new op)
```

**Offline save flow**

```mermaid
flowchart TD
    A["User edits form and presses Save"] --> V{"Local validation OK?"}
    V -- No --> V1["Show field errors<br/>nothing written"]
    V -- Yes --> T["Start IndexedDB readwrite TX<br/>workItems + outbox"]
    T --> R["Read record: data, base, baseVersion, prior ops"]
    R --> M["Write new local data immediately"]
    M --> Q{"Same-entity op with attempts = 0?"}
    Q -- Yes --> C["Coalesce: keep operationId and clientSeq<br/>recompute changedFields vs base"]
    Q -- No --> N["Create new operation:<br/>new operationId, new clientSeq,<br/>dependsOn prior unacked ops"]
    C --> S["Set record.syncStatus = PENDING"]
    N --> S
    S --> TX["Commit TX (atomic all-or-nothing)"]
    TX --> UI["Update signals: saved locally, Pending"]
    UI --> ON{"Connectivity monitor: online?"}
    ON -- Yes --> REQ["Request sync run<br/>(debounced, single-flight)"]
    ON -- No --> WAIT["Durably queued in IndexedDB<br/>until reconnect / next app start"]
```

**Coalescing vs immutability — a critical rule**

- **Only unattempted operations (`attempts == 0`) may be coalesced.** If a user edits a title five times offline, there is still one operation whose changed fields are recomputed against base. The queue stays small and requests are fewer.
- **Attempted operations are never modified.** The server may have processed the request while the response was lost. The ledger would hold a cached result under that `operationId`; changing the payload and resending would trigger `IDEMPOTENCY_KEY_REUSE` or, without the guard, lose the user's newer edit. A new edit therefore creates a **new operation** that `dependsOn` the previous one.
- **Delete cases**:
  - Unattempted CREATE, then delete → remove the local record and drop the op; nothing is sent.
  - Attempted CREATE, then delete → new DELETE depending on the CREATE.
  - Unattempted UPDATE, then delete → drop the UPDATE, enqueue DELETE with the same baseVersion.
  - Attempted UPDATE, then delete → new DELETE depending on the UPDATE.
- **Rebase on ACK**: while operation A is `IN_FLIGHT`, the user may edit again, creating operation B (`PENDING`, `dependsOn: A`). When A's successful result arrives (record version N):
  - set the record's `base` to A's server snapshot and `baseVersion = N`;
  - recompute B's `changedFields` against base N, set `baseVersion = N`, remove A from `dependsOn`; if the recomputed diff is empty (the user returned the field to the server value), drop B;
  - never overwrite `data` with A's snapshot while B exists; the local state stays the user's latest;
  - if A ends in `CONFLICT`, B's local values are part of the conflict's local state and the resolver handles the latest local intent.
- **Dependent operations**: a WorkItem CREATE may `dependsOn` a Project CREATE that has not been acknowledged, because the project must exist on the server before the work item references it. The scheduler sends an operation only when its dependencies are `DONE`. When the parent succeeds, dependents become eligible. If the parent fails permanently, dependents are blocked/reported with a clear reason. Projects are archived rather than deleted, so no parent-delete chain exists.

### 8.10 Sync engine run algorithm

**Triggers**: app bootstrap (if a local session exists) · browser `online` / server reachability restored · local write while online (1–2 s debounce) · manual "Sync now" · tab becomes visible · 60 s timer while online and visible · after conflict resolution.

**Single-flight**: an in-memory promise plus `navigator.locks.request('fieldsync-sync', { ifAvailable: true })`. If another tab holds the lock, set `rerunRequested` and check again after it completes. All tabs exchange change/sync notifications via `BroadcastChannel`.

**Steps of one run**

1. **Preflight**: require a local session; require online/reachable; refresh the access token if missing or near expiry (single-flight).
2. **Crash recovery**: reset any `IN_FLIGHT` operations in IndexedDB back to `PENDING` without reducing `attempts`. The outcome is unknown, so retrying is required; idempotency makes it safe.
3. **Push**: select eligible operations (`PENDING`, `nextAttemptAt <= now`, dependencies `DONE`) ordered by `clientSeq`, maximum 25. Before sending, mark them `IN_FLIGHT` and increment `attempts` durably. On response, apply **all results in one IndexedDB transaction**:
   - `APPLIED`/`MERGED` → remove from outbox; update record base/data/version; rebase dependent pending operations; unblock dependents; recompute record status;
   - `CONFLICT` → move the op to conflict state; insert into `conflicts`; mark the record `CONFLICT`;
   - `REJECTED` → mark `FAILED_PERMANENT` with error details; block dependents;
   - `RETRY` → return to `PENDING` with op-level backoff.
   If applying crashes, the retry gets the cached result from the ledger and applying results again is idempotent (settling the same server snapshot and removing the same op).
4. **Pull**: for each workspace, read its cursor and pull pages until `hasMore` is false or a per-run page cap is reached. Apply each page's records **and** its cursor in one IndexedDB transaction:
   - record without pending/in-flight ops: apply only if `remote.version > local.baseVersion`; set `data = base = remote`, `baseVersion = remote.version`; for tombstones, hide/mark the record and keep a local tombstone marker;
   - record with pending/in-flight ops: leave `data` and `base` untouched but still advance the cursor; the push result or conflict resolution delivers the server state for this record;
   - stale remote version (`<=` local base): ignore.
5. **Finalize**: append a bounded run summary to `syncRuns`; update SyncFacade signals; broadcast completion; if eligible work, `hasMore`, or a retry is scheduled, arrange the next run.

**On network failure**: stop the run without corrupting state (operations remain durable; the next run begins with `IN_FLIGHT → PENDING`). Run-level backoff is exponential with jitter. While offline, no timer fires; the app waits for the online/reachability event.

### 8.11 Retry policy

| Error class | Examples | Client behaviour |
|---|---|---|
| Network unreachable / offline | Fetch `TypeError`, timeout, connection reset | Pause run; wait for online/reachability; run-level backoff; queue untouched |
| Server transient | 500, 502, 503, 504, 429 | Retry with backoff; honour `Retry-After` for 429/503; keep retrying up to the cap (e.g., 5 min between attempts) with manual retry available |
| Auth transient | 401 → single-flight refresh | Retry the original request after refresh; if refresh fails, session-expired state with queue preserved |
| Auth/authorization permanent | 401 after failed refresh, 403 workspace access removed, device revoked | Stop syncing the affected scope; explain; purge local workspace data when access is gone |
| Protocol | `UNSUPPORTED_PROTOCOL_VERSION` | Stop; tell the user to update the app |
| Cursor invalid | `RESYNC_REQUIRED` | Drop cursor; bootstrap after pending work is safe |
| Per-op transient (`RETRY`) | Retry budget exhausted on a lock conflict | Op-level `PENDING` + backoff |
| Per-op permanent (`REJECTED`) | Validation, business rule, missing parent | `FAILED_PERMANENT`; show field error; block dependents |
| Per-op conflict | Version mismatch, delete/update | `CONFLICT`; user resolves |
| Storage full | `QuotaExceededError` | Local write fails cleanly, sync pauses, user is told to free space |

**Backoff**: `delay = min(cap, base × factor^attempts)` with **full jitter** (`random(0, delay)`), e.g. base 2 s, factor 2, cap 5 minutes. Jitter prevents every device from retrying in lockstep after an outage. Time is injected through `CLOCK` so retry logic is unit-testable.

### 8.12 Idempotency and duplicate handling (server)

**Ledger record**: `operation_id` (PK), `workspace_id`, `user_id`, `device_id`, `client_seq`, `entity_type`, `entity_id`, `operation_type`, `base_version`, `request_hash` (SHA-256 of the canonical semantic request), `result` (`APPLIED`/`MERGED`/`CONFLICT`/`REJECTED`/`RESOLVE`), `result_version`, `response_json` (cached response), `received_at`, `processed_at`.

**Rule**: ledger lookup + entity mutation + revision + change_log + ledger insert happen in one database transaction.

| Scenario | What happens |
|---|---|
| Response lost, client resends the same op | Ledger finds `opId`; same hash → return cached result; no second effect; client receives the original outcome |
| Entire batch resent | Already-processed ops replay cached results; unprocessed ops (if any) run now; the response is complete |
| Two concurrent duplicates | Both miss the ledger, both wait for the stream lock; the first applies, inserts the ledger row, and commits; the second re-checks the ledger after acquiring the lock and returns the cached result. The PK constraint is the final safety net |
| Same `opId`, different payload | Hash differs → `IDEMPOTENCY_KEY_REUSE`; no effect. This exposes a client bug |
| Server committed but client saw 503 | Retry hits the ledger; no double apply |
| Conflict response lost | Retry returns the cached `CONFLICT` response; the conflict row is not duplicated (unique `operation_id`) |

**Idempotency is not deduplication of different operations.** Two devices sending the same-looking change with different `operationId`s represent two intents; the ledger guarantees one effect per operation, while versions/merge decide the resulting record state.

### 8.13 Multi-device, multi-tab, initial sync, and full resync

- **Multi-device**: each device has its own outbox, `clientSeq`, cursor, and `deviceId`. Device A's write receives a stream `seq`; Device B sees it on its next pull. Devices never talk directly.
- **Multi-tab**: IndexedDB and the outbox are shared across tabs; a Web Lock permits one sync run. A local write in one tab notifies others via `BroadcastChannel` to refresh UI and consider a sync trigger. **Race to avoid**: pull's "does this record have pending work?" check and its record update must be in the same `readwrite` transaction, and UI edits must write record + outbox in one transaction. IndexedDB serialises overlapping readwrite transactions, so pull can never observe "no pending work" and then overwrite a record after a UI edit has enqueued an operation.
- **Initial sync (new device)**: login → fetch workspaces → register device → for each workspace with no cursor, pull bootstrap pages → store records and cursor per page. UI shows progress (e.g., "Syncing workspace… 300/5000"). If the user goes offline mid-bootstrap, the pages already applied remain usable and the cursor lets sync resume later.
- **Full resync**: triggered by `RESYNC_REQUIRED`, a manual "Rebuild local cache", or corruption/migration fallback. Sequence: try to push/resolve all pending work → drop the cursor → bootstrap current state without overwriting records that still have pending work → set a fresh cursor. **Never** overwrite a record with pending local operations using a stale server snapshot.

### 8.14 Crash and failure recovery matrix

| Failure point | What is durable | On restart / retry | Why it is safe |
|---|---|---|---|
| Crash before the local edit transaction commits | Nothing applied | User repeats the action; UI never said "saved" | IndexedDB transaction atomicity |
| Local edit committed, crash before sync starts | Record + outbox operation | Startup trigger pushes it | Outbox written in the same transaction |
| Crash before the server commits the push | Server transaction rolls back | Retry same `operationId`; not in ledger, applied once | DB transaction includes the ledger |
| Server committed, crash before the response reaches the client | Entity, revision, change_log, ledger | Restart resets `IN_FLIGHT → PENDING`; retry gets the cached result | Ledger + idempotent application |
| Response received, crash before applying results locally | Server committed; local op still in-flight | Retry → cached result → apply again (idempotent setters) | Ledger + idempotent local apply |
| Results applied, crash before pull starts | Local ops acknowledged; cursor unchanged | Next run pulls from the old cursor; duplicates ignored by version check | Cursor advances only with data |
| Pull page received, crash before applying it | Cursor and data unchanged | Retry the same cursor page | Idempotent page application |
| Page applied, crash before the next page | Page data + cursor committed | Resume from the new cursor | Data and cursor are atomic |
| Database down / pool exhausted | No partial commit | Run-level retry/backoff; 5xx is transient to the client | Transactions + retry policy |
| Crash during IndexedDB upgrade | Old database intact (upgrade aborts) | Next open retries the upgrade | Versioned upgrade transaction |
| Storage evicted/full | Browser may evict origin storage | App requests persistence, syncs eagerly, detects a missing DB and bootstraps; unsynced local work can be lost if the OS evicts storage — surfaced honestly | Storage limitation is explicit, not hidden |

### 8.15 Protocol options compared

| Topic | Options | Advantages | Disadvantages | Our choice / when to use |
|---|---|---|---|---|
| Direction | Push only / Pull only / Bidirectional | Push sends local changes; pull receives remote changes; bidirectional converges two-way | One-way cannot converge multiple writers | **Bidirectional: push then pull** |
| Amount | Full / Incremental | Full is simple and self-healing; incremental is cheap | Repeated full sync is expensive; incremental needs change tracking and retention | **Full bootstrap once, incremental cursor afterwards** |
| Change tracking | `updated_at > since` timestamp | Simple | Clock skew, equal timestamps, out-of-order commits, missed updates | Never for sync ordering; display only |
| | Per-record version | Excellent for conflict detection | Cannot cheaply answer "what changed since" | **Conflict detection (`baseVersion` vs `version`)** |
| | Cursor over an ordered change log | Cheap incremental reads, pagination, total order | Needs retention, invalidation, a serialisation point | **Change feed (`seq` + cursor)** |
| Delivery | Client push batch / server push notifications | Batch reduces requests; WebSocket/SSE gives real-time | Batch adds partial-failure complexity; real-time adds infrastructure | **Polling + batch push; no server push in v1** |
| Batching | One op per request / batch | Faster; needs per-op results | Bigger payload; ordering/dependencies must be explicit | **Batch ≤ 25, one transaction and result per op** |
| Pagination | None / limit + hasMore | Bounded responses, resumable | More round trips; checkpoint per page | **Limit ≤ 200 + hasMore; atomic cursor per page** |
| Change log source | App-written in the same transaction / DB triggers / CDC | App-written is explicit and ordered; CDC scales and captures all changes | CDC adds infrastructure (Debezium/Kafka); triggers hide logic | **App-written `change_log` under the stream lock (v1)** |

### 8.16 Distributed systems concepts demonstrated in this project

| Concept | Meaning | Where it appears here |
|---|---|---|
| **Strong vs eventual consistency** | Strong: reads see the latest write; eventual: replicas converge once updates stop | Server reads from one database are strongly consistent; devices converge only after sync → eventual consistency across replicas |
| **Network partition** | Nodes cannot exchange messages for a period | Offline browser is partitioned from the server; both sides keep accepting changes, so they diverge |
| **CAP theorem (practical view)** | Under a partition, trade consistency against availability | The client chooses availability for local work; the server database chooses consistency and serialises writes; the protocol reconciles later via merge/conflicts |
| **Idempotency** | Repeating a request has the same effect as doing it once | `operationId` + ledger + `resolutionId` |
| **At-least-once delivery** | Sender retries until acknowledged; duplicates are possible | Client retries after timeouts/5xx; a response may be lost after a commit |
| **Effectively-once** | At-least-once delivery + idempotent handling = one effect | Duplicate push returns the cached result |
| **Optimistic concurrency control** | Detect conflicts at write time using versions instead of locking upfront | `@Version` + `baseVersion`; true conflict → manual resolution |
| **Pessimistic locking** | Lock before modifying | Stream row `FOR UPDATE` serialises workspace mutations and orders `seq` |
| **Clock skew** | Different machines disagree about time | Client timestamps never order operations; sequence is allocated under a lock; server timestamps are for display |
| **Causality and ordering** | Which event came after which | `clientSeq` per device, `version` per record, `seq` per workspace, `dependsOn` for parent/child |
| **Concurrent updates** | Two operations based on the same base | Field-level three-way merge; conflict when the same field diverges |
| **Retry with exponential backoff + jitter** | Avoid hammering a failing service | Run-level and op-level backoff; `Retry-After` respected |
| **Dead-letter / permanently failed** | Work that cannot succeed by retrying | `FAILED_PERMANENT` operations visible in Sync Center; never silently dropped |
| **Checkpointing** | Persist progress so work can resume | Cursor per workspace; page + cursor atomic; resumable bootstrap |
| **Anti-entropy / reconciliation** | Compare replicas and repair differences | Bootstrap/resync, pull after push, conflict resolution, status repair pass |
| **Exactly-once impossibility over unreliable networks** | Duplicates/loss cannot both be eliminated by transport alone | We do not claim exactly-once delivery; we build effectively-once effects with idempotency |
| **Consensus (FLP/Paxos/Raft)** | Agreement among replicated nodes under failures | Not needed here because one authoritative database is the single writer — and knowing when *not* to introduce distributed consensus is itself an architectural decision |

### 8.17 Protocol versioning and compatibility

- **API major version in URL** (`/api/v1`); breaking HTTP API changes → `/api/v2`.
- **Sync protocol version header** (`X-Sync-Protocol-Version: 1`) on push, pull, resolve, and status; responses echo `protocolVersion` and the supported range. Unsupported → `UNSUPPORTED_PROTOCOL_VERSION`. Bump only for incompatible sync semantics, not for additive fields.
- **Additive evolution**: optional fields and entity types; old servers ignore unknown fields; old clients ignore unknown response fields. Clients must display unknown enum values gracefully (fallback label) rather than crash. An old client receiving an unknown entity type ignores it without breaking sync for known types.
- **Deprecation**: document, expose minimum supported client/protocol version if needed, and monitor client versions via device metadata before removing support.
- **Database migrations** follow expand–contract and are independent of API version.

### 8.18 Sync observability and diagnostics

- **Server**: request logs, ledger, audit, metrics. `operationId` belongs in logs/traces, never in metric labels (unbounded cardinality). Metrics: results by type, batch size, durations, open conflicts, lock wait, retries.
- **Client Sync Center**: connection/reachability, last successful sync, current phase, pending counts by state, next retry time, failed ops with error codes, open conflicts, per-workspace cursor, bounded recent run history, app version, deviceId, sanitised "Copy diagnostics".
- **Correlation**: the client sends a `syncRunId`/`X-Request-Id` (or W3C `traceparent`); the server logs it alongside `operationId`, so a user-provided support code can locate server logs without exposing sensitive data.

---

## 9. Database schema proposal

### 9.1 Conventions

- **IDs**: domain records (`projects`, `work_items`) and sync identities (`operation_id`, conflict IDs) are application-generated UUIDs; users, devices, tokens, conflicts, audit rows may be server-generated UUIDs. No database extension is needed to generate UUIDs.
- **Time**: `timestamptz` storing UTC; Java `Instant`. `due_date` is `date` (Java `LocalDate`) because it is a calendar date, not an instant.
- **Naming**: snake_case, plural table names, `<table>_id` foreign keys. Hibernate physical naming strategy aligned with Flyway.
- **Versioning**: `version bigint NOT NULL` on synced entities, mapped as JPA `@Version`; `CHECK (version >= 1)`.
- **Deletes**: `projects` are archived (a normal synced field), never deleted. `work_items` use soft delete (`deleted_at`, `deleted_by`) + tombstone revision. No `ON DELETE CASCADE` on synced data; FKs default to `RESTRICT` so accidental data loss fails loudly.
- **JSONB** is used only for immutable snapshots, cached API responses, and metadata — never as a substitute for the typed current-state tables.
- **No server-only uniqueness constraints on user-editable synced fields** (no unique project name or work item title), because those cannot be validated offline and would turn ordinary edits into permanent sync rejections.

### 9.2 Tables

#### `users`
- Columns: `id uuid PK`, `email varchar(320) NOT NULL`, `password_hash varchar(255) NOT NULL`, `display_name varchar(100) NOT NULL`, `status varchar(20) NOT NULL CHECK (status IN ('ACTIVE','DISABLED'))`, `created_at`, `updated_at`.
- Indexes: unique index on `lower(email)` (emails are stored normalised; uniqueness is case-insensitive).
- Notes: users are disabled, not deleted, so audit/history references remain valid.

#### `devices`
- Columns: `id uuid PK` (server-issued `deviceId`), `user_id uuid NOT NULL FK users`, `install_id uuid NOT NULL` (random per browser profile, generated client-side), `name varchar(100)`, `platform varchar(40)`, `app_version varchar(30)`, `status varchar(20) NOT NULL CHECK (status IN ('ACTIVE','REVOKED'))`, `created_at`, `last_seen_at`, `revoked_at`.
- Constraints/indexes: partial unique index on `(user_id, install_id) WHERE status = 'ACTIVE'` so one active device exists per browser installation while revoked devices remain as history (signing in again creates a fresh active device); index on `(user_id, created_at)`.
- Notes: a different browser profile generates a new `installId` and therefore a new device. Device registration requires authentication and connectivity.

#### `refresh_tokens`
- Columns: `id uuid PK`, `user_id uuid NOT NULL FK users`, `device_id uuid NOT NULL FK devices`, `family_id uuid NOT NULL`, `token_hash varchar(64) NOT NULL UNIQUE` (SHA-256 hex), `created_at`, `expires_at`, `used_at`, `revoked_at`, `replaced_by_id uuid NULL FK refresh_tokens`.
- Indexes: `(family_id)`, `(user_id, device_id)`, `(expires_at)` for cleanup.
- Notes: only the hash is stored. Rotation marks the old token used and links the replacement. Presenting a token with `used_at`/`revoked_at` set indicates reuse: revoke the whole family. Row-level locking (`SELECT ... FOR UPDATE`) during refresh prevents two concurrent refreshes from both succeeding.

#### `workspaces`
- Columns: `id uuid PK`, `name varchar(120) NOT NULL CHECK (char_length(btrim(name)) > 0)`, `owner_user_id uuid NOT NULL FK users`, `created_at`, `updated_at`.
- Notes: workspace creation also inserts an `OWNER` membership row and a `sync_streams` row in the same transaction.

#### `workspace_members`
- Columns: `workspace_id uuid NOT NULL FK workspaces`, `user_id uuid NOT NULL FK users`, `role varchar(20) NOT NULL CHECK (role IN ('OWNER','MEMBER'))`, `joined_at`.
- Primary key: `(workspace_id, user_id)`. Index: `(user_id)` for "my workspaces".
- Notes: the owner always has an `OWNER` row. The composite PK is referenced by `work_items` to guarantee assignees are members of the same workspace.

#### `projects`
- Columns: `id uuid PK` (client-generated), `workspace_id uuid NOT NULL FK workspaces`, `name varchar(120) NOT NULL CHECK (char_length(btrim(name)) > 0)`, `description text NOT NULL DEFAULT ''`, `archived boolean NOT NULL DEFAULT false`, `version bigint NOT NULL CHECK (version >= 1)`, `created_at`, `updated_at`, `created_by uuid NOT NULL`, `updated_by uuid NOT NULL`, `last_modified_device_id uuid`, `last_change_seq bigint NOT NULL`.
- Constraints/indexes: `UNIQUE (id, workspace_id)` (target for composite FK from `work_items`); index `(workspace_id, last_change_seq)` for bootstrap pagination; optional partial index on `(workspace_id) WHERE archived = false`.
- Notes: `last_change_seq` is the `seq` of the latest accepted change; bootstrap pulls live rows ordered by it. No soft delete.

#### `work_items`
- Columns: `id uuid PK` (client-generated), `workspace_id uuid NOT NULL`, `project_id uuid NOT NULL`, `title varchar(200) NOT NULL CHECK (char_length(btrim(title)) > 0)`, `description text NOT NULL DEFAULT ''`, `status varchar(20) NOT NULL CHECK (status IN ('TODO','IN_PROGRESS','BLOCKED','DONE'))`, `priority varchar(20) NOT NULL CHECK (priority IN ('LOW','MEDIUM','HIGH','URGENT'))`, `assignee_id uuid NULL`, `due_date date NULL`, `version bigint NOT NULL CHECK (version >= 1)`, `created_at`, `updated_at`, `deleted_at timestamptz NULL`, `deleted_by uuid NULL`, `created_by uuid NOT NULL`, `updated_by uuid NOT NULL`, `last_modified_device_id uuid`, `last_change_seq bigint NOT NULL`.
- Constraints:
  - `FOREIGN KEY (project_id, workspace_id) REFERENCES projects(id, workspace_id)` — a work item's project must be in the same workspace.
  - `FOREIGN KEY (workspace_id, assignee_id) REFERENCES workspace_members(workspace_id, user_id)` — when `assignee_id` is not null, the assignee must be a workspace member. This is what makes member removal fail while assigned items exist (`409 WORKSPACE_MEMBER_HAS_ASSIGNMENTS`); the removal flow requires reassignment first.
  - `CHECK (deleted_at IS NOT NULL OR version >= 1)` is implied by NOT NULL; the meaningful checks are the enum and non-blank-title checks.
- Indexes:
  - `(workspace_id, last_change_seq)` for bootstrap pagination;
  - `(workspace_id, project_id) WHERE deleted_at IS NULL` for live lists by project;
  - `(workspace_id, assignee_id) WHERE deleted_at IS NULL` for "my work";
  - `(workspace_id, status) WHERE deleted_at IS NULL` for filters;
  - `(id)` is the PK.
- Notes: tombstones keep their row (and `assignee_id`), so a removed member with only deleted assigned items can still be removed.

#### `sync_streams`
- Columns: `workspace_id uuid PK FK workspaces`, `last_change_seq bigint NOT NULL DEFAULT 0`, `min_available_seq bigint NOT NULL DEFAULT 0`, `updated_at timestamptz NOT NULL`.
- Purpose: the per-workspace sequence allocator and lock target. All sync mutation transactions lock this row first. `min_available_seq` supports future change-log pruning and `RESYNC_REQUIRED`.
- Notes: kept separate from `workspaces` so the frequently updated counter does not bloat/contend with workspace metadata rows.

#### `record_revisions`
- Columns: `workspace_id uuid NOT NULL`, `entity_type varchar(30) NOT NULL CHECK (entity_type IN ('PROJECT','WORK_ITEM'))`, `entity_id uuid NOT NULL`, `version bigint NOT NULL CHECK (version >= 1)`, `data jsonb NOT NULL` (full field snapshot, including all user-editable fields), `changed_fields jsonb NOT NULL DEFAULT '[]'` (array of field names), `deleted boolean NOT NULL DEFAULT false`, `operation_id uuid NULL` (producing operation/resolution), `created_at`, `created_by uuid`, `device_id uuid`.
- Primary key: `(workspace_id, entity_type, entity_id, version)`.
- Notes: immutable history; supplies the base snapshot for three-way merge. JSONB avoids two near-identical revision table schemas; the typed current-state table remains the authoritative schema for fields. The entity payload is validated before writing.

#### `change_log`
- Columns: `workspace_id uuid NOT NULL`, `seq bigint NOT NULL`, `entity_type varchar(30) NOT NULL`, `entity_id uuid NOT NULL`, `entity_version bigint NOT NULL`, `change_type varchar(10) NOT NULL CHECK (change_type IN ('UPSERT','DELETE'))`, `created_at timestamptz NOT NULL`.
- Primary key: `(workspace_id, seq)` — this is the pull index (`WHERE workspace_id = ? AND seq > ? ORDER BY seq LIMIT ?`).
- Notes: `seq` is allocated from `sync_streams.last_change_seq` while holding that row's lock, so `seq` order equals commit order. One row per accepted state change; a conflict does not add a row; resolution adds one.

#### `sync_operations` (idempotency and outcome ledger)
- Columns: `operation_id uuid PK`, `workspace_id uuid NOT NULL`, `user_id uuid NOT NULL`, `device_id uuid NOT NULL`, `client_seq bigint NULL`, `operation_type varchar(20) NOT NULL CHECK (operation_type IN ('CREATE','UPDATE','DELETE','RESOLVE'))`, `entity_type varchar(30) NOT NULL`, `entity_id uuid NOT NULL`, `base_version bigint`, `request_hash varchar(64) NOT NULL`, `result varchar(20) NOT NULL CHECK (result IN ('APPLIED','MERGED','CONFLICT','REJECTED','RESOLVE'))`, `result_version bigint NULL`, `response jsonb NOT NULL`, `received_at`, `processed_at`.
- Constraints/indexes: PK `operation_id`; non-unique index `(device_id, client_seq)`; index `(workspace_id, processed_at)`; index `(entity_type, entity_id)`.
- Notes: rows are immutable outcomes. `client_seq` is required for `CREATE`/`UPDATE`/`DELETE` (from the outbox) and is `NULL` for `RESOLVE` (sent online from the resolver, not queued). For `RESOLVE`, `operation_id` is the client's `resolutionId`, `base_version` is `expectedEntityVersion`, `entity_type`/`entity_id` describe the conflicted entity, and `request_hash` is computed from the canonical resolution request. No pruning in v1; production retention is discussed in §9.4.
- **Why `(device_id, client_seq)` is not unique**: `clientSeq` is a device-local ordering aid, not an identity. If a browser profile's local database is reset while the installation ID is retained, the counter restarts and would collide with historical rows for the same device. Uniqueness of work comes from `operation_id`; ordering is enforced by the client's send order and the ledger. The index exists for diagnostics and audits.

#### `sync_conflicts`
- Columns: `id uuid PK`, `operation_id uuid NOT NULL UNIQUE FK sync_operations`, `workspace_id uuid NOT NULL`, `entity_type varchar(30) NOT NULL`, `entity_id uuid NOT NULL`, `conflict_type varchar(30) NOT NULL CHECK (conflict_type IN ('FIELD_UPDATE','DELETE_UPDATE','UPDATE_DELETE','BASE_UNAVAILABLE'))`, `base_version bigint NOT NULL`, `server_version bigint NOT NULL`, `conflict_fields jsonb NOT NULL DEFAULT '[]'`, `base_snapshot jsonb NULL`, `local_snapshot jsonb NOT NULL`, `server_snapshot jsonb NOT NULL`, `status varchar(20) NOT NULL CHECK (status IN ('OPEN','RESOLVED'))`, `resolution_operation_id uuid NULL UNIQUE`, `resolution jsonb NULL`, `created_at`, `resolved_at`, `resolved_by uuid NULL`.
- Indexes: partial index `(workspace_id, created_at) WHERE status = 'OPEN'` for Sync Center/metrics; `(entity_type, entity_id)`.
- Notes: the original operation's ledger row references the conflict response; after resolution the conflict stays as audit evidence. A unique FK to `sync_operations(resolution_operation_id)` links to the `RESOLVE` ledger row.

#### `audit_events`
- Columns: `id bigint GENERATED ALWAYS AS IDENTITY PK`, `workspace_id uuid NULL`, `actor_user_id uuid NULL`, `device_id uuid NULL`, `action varchar(80) NOT NULL`, `entity_type varchar(40) NULL`, `entity_id uuid NULL`, `metadata jsonb NOT NULL DEFAULT '{}'`, `created_at timestamptz NOT NULL`.
- Indexes: `(workspace_id, created_at DESC)`, `(actor_user_id, created_at DESC)`.
- Notes: append-only; metadata contains identifiers and outcomes, never record bodies or secrets.

#### `device_sync_state` (operational)
- Columns: `device_id uuid NOT NULL`, `workspace_id uuid NOT NULL`, `last_pulled_seq bigint NOT NULL DEFAULT 0`, `last_seen_at timestamptz NOT NULL`, `app_version varchar(30)`.
- Primary key: `(device_id, workspace_id)`. Index `(workspace_id, last_pulled_seq)`.
- Notes: updated when a device pulls. It is **not** the source of truth for cursors (the client holds its own cursor); it supports observability, conflict/metrics per workspace, and future change-log retention decisions (prune only below the minimum cursor of active devices). It can be added in M7 if not needed earlier.

### 9.3 Entity-relationship diagram

```mermaid
erDiagram
    USERS ||--o{ DEVICES : owns
    USERS ||--o{ REFRESH_TOKENS : authenticates
    DEVICES ||--o{ REFRESH_TOKENS : issued_to
    USERS ||--o{ WORKSPACES : owns
    USERS ||--o{ WORKSPACE_MEMBERS : joins
    WORKSPACES ||--o{ WORKSPACE_MEMBERS : includes
    WORKSPACES ||--|| SYNC_STREAMS : "has stream"
    WORKSPACES ||--o{ PROJECTS : contains
    PROJECTS ||--o{ WORK_ITEMS : contains
    WORKSPACE_MEMBERS ||--o{ WORK_ITEMS : "assigned to"
    WORKSPACES ||--o{ RECORD_REVISIONS : snapshots
    WORKSPACES ||--o{ CHANGE_LOG : emits
    WORKSPACES ||--o{ SYNC_OPERATIONS : processes
    DEVICES ||--o{ SYNC_OPERATIONS : submits
    SYNC_OPERATIONS ||--o| SYNC_CONFLICTS : opens
    SYNC_OPERATIONS ||--o| SYNC_CONFLICTS : resolves
    WORKSPACES ||--o{ AUDIT_EVENTS : logs
    DEVICES ||--o{ DEVICE_SYNC_STATE : tracks
    WORKSPACES ||--o{ DEVICE_SYNC_STATE : tracks

    USERS {
        uuid id PK
        varchar email UK
        varchar password_hash
        varchar display_name
        varchar status
        timestamptz created_at
    }
    DEVICES {
        uuid id PK
        uuid user_id FK
        uuid install_id
        varchar name
        varchar status
        timestamptz last_seen_at
    }
    REFRESH_TOKENS {
        uuid id PK
        uuid user_id FK
        uuid device_id FK
        uuid family_id
        varchar token_hash UK
        timestamptz expires_at
        timestamptz used_at
        timestamptz revoked_at
    }
    WORKSPACES {
        uuid id PK
        varchar name
        uuid owner_user_id FK
        timestamptz created_at
    }
    WORKSPACE_MEMBERS {
        uuid workspace_id PK, FK
        uuid user_id PK, FK
        varchar role
        timestamptz joined_at
    }
    SYNC_STREAMS {
        uuid workspace_id PK, FK
        bigint last_change_seq
        bigint min_available_seq
    }
    PROJECTS {
        uuid id PK
        uuid workspace_id FK
        varchar name
        text description
        boolean archived
        bigint version
        bigint last_change_seq
    }
    WORK_ITEMS {
        uuid id PK
        uuid workspace_id FK
        uuid project_id FK
        varchar title
        varchar status
        varchar priority
        uuid assignee_id FK
        date due_date
        bigint version
        timestamptz deleted_at
        bigint last_change_seq
    }
    RECORD_REVISIONS {
        uuid workspace_id PK, FK
        varchar entity_type PK
        uuid entity_id PK
        bigint version PK
        jsonb data
        boolean deleted
        uuid operation_id
    }
    CHANGE_LOG {
        uuid workspace_id PK, FK
        bigint seq PK
        varchar entity_type
        uuid entity_id
        bigint entity_version
        varchar change_type
    }
    SYNC_OPERATIONS {
        uuid operation_id PK
        uuid workspace_id FK
        uuid device_id FK
        bigint client_seq
        varchar operation_type
        varchar result
        varchar request_hash
        jsonb response
    }
    SYNC_CONFLICTS {
        uuid id PK
        uuid operation_id FK
        uuid workspace_id FK
        varchar conflict_type
        jsonb conflict_fields
        varchar status
        uuid resolution_operation_id FK
    }
    AUDIT_EVENTS {
        bigint id PK
        uuid workspace_id FK
        uuid actor_user_id FK
        varchar action
        jsonb metadata
        timestamptz created_at
    }
    DEVICE_SYNC_STATE {
        uuid device_id PK, FK
        uuid workspace_id PK, FK
        bigint last_pulled_seq
        timestamptz last_seen_at
    }
```

(`record_revisions.entity_id` is a polymorphic reference to `projects.id` or `work_items.id`; it is intentionally not a single foreign key. The `operations → conflicts` lines represent the original operation and the resolution operation.)

### 9.4 Normalisation, retention, and integrity notes

- **Normalisation**: current-state tables are normalised (3NF). `record_revisions`, `sync_operations.response`, `sync_conflicts` snapshots, and `audit_events.metadata` deliberately store JSON snapshots because they are immutable point-in-time artifacts where schema flexibility matters more than relational querying. This is a documented trade-off, not accidental duplication.
- **Integrity beyond application code**: enum CHECKs, non-blank text checks, composite FKs for workspace consistency and assignee membership, the primary key on `operation_id`, and the unique `(workspace_id, entity_type, entity_id, version)` revision key prevent many classes of sync bugs even if application logic regresses.
- **History growth**: v1 keeps all revisions and change log rows (small initial datasets). For production: estimate size, monitor, and design retention. Pruning `change_log` requires tracking active device cursors (`device_sync_state` or explicit retention policy), setting `min_available_seq`, and returning `RESYNC_REQUIRED` to lagging clients. Never prune revisions still needed as merge bases for active clients; a safe policy is to keep all revisions or prune only below the minimum base version and handle `BASE_UNAVAILABLE` explicitly.
- **Audit retention**: `audit_events` and `sync_operations` grow forever unless retention is defined; a production plan should state retention periods for security/compliance and privacy (PII minimisation).

---

## 10. API endpoint proposal

### 10.1 Conventions

- Base path `/api/v1`; JSON UTF-8 for requests and responses; ISO-8601 UTC timestamps (e.g. `2026-12-22T10:15:30Z`); UUID identifiers.
- The SPA is served from the same origin as the API; in development `/api` is proxied by the Angular dev server.
- Auth: `Authorization: Bearer <access token>` for all endpoints except register/login/refresh. Refresh/logout use the HttpOnly refresh cookie plus CSRF header.
- Sync endpoints require `X-Device-Id` and `X-Sync-Protocol-Version`; the server verifies the device belongs to the authenticated user and is `ACTIVE`, and rejects unsupported protocol versions. Other device-scoped endpoints (where used) require `X-Device-Id`.
- Errors: RFC 9457 `application/problem+json` for request-level failures; per-operation outcomes in a `200` push response.
- Pagination: `limit` and opaque cursor; no offset pagination for sync.
- Idempotency: sync operations are idempotent by `operationId`; conflict resolutions by `resolutionId` in the body. There is no generic `Idempotency-Key` header for other endpoints.
- Versioning: `/api/v1` for the HTTP API; `X-Sync-Protocol-Version` for sync semantics; response bodies echo `protocolVersion`.

### 10.2 Endpoints

#### Auth and profile

| Method | Path | Auth | Purpose | Success | Main errors |
|---|---|---|---|---|---|
| POST | `/api/v1/auth/register` | Public | Create user + personal workspace + stream; auto-login | `201` user + access token; refresh cookie | `409 EMAIL_ALREADY_REGISTERED`, `400 VALIDATION_FAILED` |
| POST | `/api/v1/auth/login` | Public | Verify credentials, upsert the device by `installId`, create a refresh session family; return access token, user, and `deviceId` | `200` access token + user + device; refresh cookie | `401 AUTH_INVALID_CREDENTIALS`, `403 AUTH_ACCOUNT_DISABLED` |
| POST | `/api/v1/auth/refresh` | Refresh cookie + CSRF | Rotate refresh token, issue new access token | `200` access token; rotated cookie | `401 AUTH_TOKEN_EXPIRED`, `401 AUTH_REFRESH_REUSED`, `403 AUTH_DEVICE_REVOKED` |
| POST | `/api/v1/auth/logout` | Refresh cookie + CSRF | Revoke current refresh family, clear cookie; optionally revoke device session | `204` | `401` |
| GET | `/api/v1/users/me` | Bearer | Current user profile and accessible workspaces summary | `200` | `401` |

Notes: login/register take `installId` (and device name/platform) so a refresh-token family is bound to a device from the start. If registration auto-logs in, it follows the same cookie rules as login. Login CSRF is mitigated by same-origin deployment, `SameSite`, and an Origin check; it is documented in §13.

#### Devices

| Method | Path | Auth | Purpose | Success | Main errors |
|---|---|---|---|---|---|
| POST | `/api/v1/devices` | Bearer (no `X-Device-Id` required) | Register or update this browser installation (`installId`, name, platform, appVersion); returns server `deviceId` — used to refresh metadata or re-register after a local reset | `200`/`201` device | `400 VALIDATION_FAILED` |
| GET | `/api/v1/devices` | Bearer | List the user's devices | `200` | `401` |
| DELETE | `/api/v1/devices/{deviceId}` | Bearer | Revoke a device (refresh family + active status); current device logs out after pending-work check | `204` | `404 DEVICE_NOT_FOUND` |

#### Workspaces and members

| Method | Path | Auth | Purpose | Success | Main errors |
|---|---|---|---|---|---|
| GET | `/api/v1/workspaces` | Bearer | List workspaces the user belongs to (role, owner, name) | `200` | `401` |
| POST | `/api/v1/workspaces` | Bearer | Create a workspace; caller becomes OWNER; stream created | `201` | `400 VALIDATION_FAILED` |
| GET | `/api/v1/workspaces/{wsId}` | Member | Workspace details | `200` | `403 WORKSPACE_ACCESS_DENIED` |
| GET | `/api/v1/workspaces/{wsId}/members` | Member | List members (for assignee picker cache) | `200` | `403` |
| POST | `/api/v1/workspaces/{wsId}/members` | Owner | Add an existing user by email as MEMBER | `201` | `403`, `404 USER_NOT_FOUND`, `409 MEMBER_ALREADY_EXISTS` |
| DELETE | `/api/v1/workspaces/{wsId}/members/{userId}` | Owner | Remove a member | `204` | `409 WORKSPACE_MEMBER_HAS_ASSIGNMENTS`, `409 CANNOT_REMOVE_OWNER` |

#### Synchronization

All endpoints in this table require `Authorization: Bearer`, `X-Device-Id`, and `X-Sync-Protocol-Version`.

| Method | Path | Auth | Purpose | Success | Main errors |
|---|---|---|---|---|---|
| POST | `/api/v1/workspaces/{wsId}/sync/push` | Member + `X-Device-Id` | Process a batch of operations; return per-op results | `200 { results[], serverTime, protocolVersion }` | `400 VALIDATION_FAILED`, `400/426 UNSUPPORTED_PROTOCOL_VERSION`, `401`, `403 WORKSPACE_ACCESS_DENIED`, `403 AUTH_DEVICE_REVOKED` |
| GET | `/api/v1/workspaces/{wsId}/sync/pull?cursor=&limit=` | Member + `X-Device-Id` | Bootstrap or incremental changes page | `200 { changes[], nextCursor, hasMore, serverTime }` | `400 INVALID_CURSOR`, `410 RESYNC_REQUIRED`, `403` |
| POST | `/api/v1/workspaces/{wsId}/sync/conflicts/{conflictId}/resolve` | Member + `X-Device-Id` | Apply a user's resolution | `200 { result, version, record }` | `409 CONFLICT_RESOLUTION_STALE` (with latest server snapshot), `409 CONFLICT_NOT_OPEN`, `404 CONFLICT_NOT_FOUND`, `422 RESOLUTION_INVALID` |
| GET | `/api/v1/workspaces/{wsId}/sync/status` | Member + `X-Device-Id` | Lightweight reachability/diagnostic check: protocol range, stream high-water seq, server time | `200` | `403` |

**Push limits and semantics**

- Maximum 25 operations per request (configurable via `APP_CONFIG` and server property, but client and server defaults must match); maximum body size enforced by the server.
- Operations in a batch are processed sequentially in `clientSeq` order. Each has its own transaction and result. A batch is not atomic.
- `CONFLICT` and `REJECTED` are normal per-operation outcomes (HTTP 200). Only envelope-level problems fail the whole request.
- If the server cannot process a particular op due to transient contention, it returns `RETRY` for that op rather than failing the batch.
- A duplicate `operationId` with the same canonical payload returns the cached result; a different payload returns `IDEMPOTENCY_KEY_REUSE` for that op.

**Pull limit and semantics**

- `cursor` absent → start bootstrap: capture a fixed high-water mark `H0` and page live records with `last_change_seq <= H0`. The returned cursor encodes bootstrap mode (`afterSeq`, `H0`). When the last page is returned, `nextCursor` becomes an incremental cursor at `H0`.
- `cursor` present → resume bootstrap (if the cursor is in bootstrap mode) or pull incremental changes (`change_log` where `seq > cursor`, including tombstones).
- `limit` default 100, max 200. Response `nextCursor` always reflects the last position covered by this page; the client persists it atomically with the page.
- Cursor payload is opaque and bound to `(userId, workspaceId)`; a cursor from another workspace/user is `INVALID_CURSOR`.

**Resolution request (shape)**

```json
{
  "resolutionId": "d4e5f6a7-...",
  "expectedEntityVersion": 7,
  "action": "SAVE",
  "fields": {
    "description": "Final text chosen by the user",
    "status": "DONE"
  }
}
```

- `action`: `SAVE` (apply the supplied final field values; for `UPDATE_DELETE` this restores the record as a new version) or `DELETE` (apply/accept a tombstone; for `FIELD_UPDATE` both `SAVE` and `DELETE` are meaningful only where the resolver offers them; for `DELETE_UPDATE`, `DELETE` means delete anyway and `SAVE` means keep the server version/merged values).
- `fields` is the complete final record for `SAVE` (or the full merged snapshot) and is validated with the same rules as normal writes.
- `expectedEntityVersion` must equal the current server `version` at resolution time. If the entity changed since the conflict was created, return `409 CONFLICT_RESOLUTION_STALE` with the latest server snapshot. The conflict stays `OPEN`; the server refreshes the conflict's recorded `server_snapshot`/`server_version` for diagnostics, and the client re-presents the choice against the new version before resubmitting.
- Replaying the same `resolutionId` returns the stored result.

#### Read-only inspection endpoints (optional, not used by the offline client)

| Method | Path | Purpose |
|---|---|---|
| GET | `/api/v1/workspaces/{wsId}/projects` | Live projects (debugging/ops/curl demos) |
| GET | `/api/v1/workspaces/{wsId}/projects/{projectId}/work-items` | Live work items in a project |
| GET | `/api/v1/workspaces/{wsId}/work-items/{id}` | Live work item |

The SPA does **not** use these for its own data; its source is IndexedDB kept current by sync. Writes are not available here, so there is exactly one write path: the sync protocol. These endpoints exist to make demos, debugging, and API documentation easier.

#### Operational endpoints

- `/actuator/health` (liveness/readiness) and `/actuator/info` (minimal) on the management port; `/actuator/metrics`, `/actuator/prometheus` restricted to operators. The management port is not publicly exposed in production topology.
- OpenAPI JSON (`/v3/api-docs`) and UI (`/swagger-ui.html` or equivalent) enabled in dev only. M3 exports an OpenAPI snapshot as a build artifact.

### 10.3 Error codes and HTTP status usage

| HTTP | Code (problem `type`/extension) | Meaning |
|---|---|---|
| 400 | `VALIDATION_FAILED` | Malformed envelope, invalid UUID, limit exceeded |
| 400/426 | `UNSUPPORTED_PROTOCOL_VERSION` | Client protocol not supported; response lists supported versions |
| 400 | `INVALID_CURSOR` | Cursor malformed or bound to another workspace/user |
| 401 | `AUTH_TOKEN_EXPIRED` / `AUTH_INVALID_TOKEN` | Access token missing/expired/invalid |
| 401 | `AUTH_REFRESH_REUSED` | Refresh token reuse detected; family revoked |
| 403 | `WORKSPACE_ACCESS_DENIED` | Not a member (or workspace does not exist for this user) |
| 403 | `AUTH_DEVICE_REVOKED` | Device revoked or not owned by user |
| 404 | `RESOURCE_NOT_FOUND` | Unknown conflict/device/user |
| 409 | `CONFLICT_RESOLUTION_STALE` | Entity version changed; latest snapshot returned |
| 200 (per-op) | `IDEMPOTENCY_KEY_REUSE` | Same `operationId` with a different payload; the operation is rejected without effect, the rest of the batch is unaffected |
| 409 | `WORKSPACE_MEMBER_HAS_ASSIGNMENTS` | Cannot remove member with assigned work items |
| 410 | `RESYNC_REQUIRED` | Cursor older than available history |
| 422 | `RESOLUTION_INVALID` | Resolution action/fields invalid for this conflict type |
| 429 | `RATE_LIMITED` | Optional; honour `Retry-After` |
| 500/503 | `INTERNAL_ERROR` / `SERVICE_UNAVAILABLE` | Transient/server failure, retryable |

Per-operation outcomes and their client handling are defined in §8.11.

---

## 11. Entity relationship diagram

See §9.3 for the Mermaid ERD and the table definitions in §9.2.

---

## 12. Folder structures

### 12.1 Repository root

```text
test-offline-sync/
├── README.md                     # overview, quick start, architecture links
├── Makefile                      # dev, db-up, db-down, test targets
├── .env.example                  # documented local overrides (DB name/user/password/port, server port)
├── docs/
│   ├── ARCHITECTURE.md           # this document
│   ├── adr/                      # ADR-0001-tech-baseline.md, ADR-0002-sync-protocol.md, ...
│   ├── engineering-notes/        # implementation notes, invariants, failure postmortems
│   ├── runbooks/                 # local dev, debugging sync failures, release/rollback
│   └── openapi/                  # exported OpenAPI snapshot
├── spikes/                       # M0 compatibility spikes (see spikes/README.md)
├── backend/                      # Spring Boot 4.2 Maven project
├── frontend/                     # Angular 22 workspace
├── e2e/                          # Playwright tests, fixtures, fault-injection helpers
├── infra/
│   ├── compose/                  # docker-compose.yml, chaos profile, nginx configs
│   └── docker/                   # backend/frontend Dockerfiles (multi-stage)
├── scripts/                      # dev helpers, seed data, load generation
└── .github/workflows/            # CI: backend, frontend, e2e
```

A single repository keeps API contract, client, tests, infrastructure, and docs in lockstep. Separate repositories or versioned client packages would only be preferable if different teams owned them independently. At the time of writing, `backend/`, `frontend/`, `infra/compose/`, `scripts/`, and `.github/workflows/` exist from M1, and the M0 spikes remain under `spikes/`. `e2e/` and the remaining infrastructure arrive in later milestones.

### 12.2 Backend structure

```text
backend/
├── pom.xml
├── mvnw / mvnw.cmd / .mvn/wrapper/
├── Dockerfile
└── src/
    ├── main/
    │   ├── java/com/fieldsync/
    │   │   ├── FieldSyncApplication.java
    │   │   ├── common/
    │   │   │   ├── config/            # Clock, Jackson, web, management config
    │   │   │   ├── error/             # ProblemDetail advice, ErrorCode, exceptions
    │   │   │   ├── id/                # UUID helpers, Clock-based ids
    │   │   │   └── observability/     # MDC filter, metrics helpers
    │   │   ├── auth/
    │   │   │   ├── api/               # AuthController, DeviceController, DTO records
    │   │   │   ├── application/       # AuthService, TokenService, DeviceService
    │   │   │   ├── domain/            # User, RefreshToken, Device
    │   │   │   └── infrastructure/    # repositories, JWT codec, password encoder
    │   │   ├── workspace/
    │   │   │   ├── api/               # WorkspaceController, MemberController
    │   │   │   ├── application/       # WorkspaceService, MembershipService, WorkspaceAccessPolicy
    │   │   │   ├── domain/            # Workspace, WorkspaceMember, Role
    │   │   │   └── infrastructure/
    │   │   ├── project/
    │   │   │   ├── api/ application/ domain/ infrastructure/
    │   │   ├── workitem/
    │   │   │   ├── api/ application/ domain/ infrastructure/
    │   │   └── sync/
    │   │       ├── api/               # SyncController, ConflictController, DTO records
    │   │       ├── application/       # PushService, PullService, ConflictResolutionService,
    │   │       │                      # SyncOperationProcessor, SyncStreamService
    │   │       ├── merge/             # FieldDiff, ThreeWayMerge, MergeOutcome, ConflictClassifier
    │   │       ├── protocol/          # entity handler contracts, snapshot mappers
    │   │       ├── domain/            # SyncOperation, SyncConflict, RecordRevision, ChangeLogEntry, SyncStream
    │   │       └── infrastructure/    # repositories, handler registry, JSONB mapping
    │   └── resources/
    │       ├── application.yml
    │       ├── application-local.yml
    │       ├── logback-spring.xml
    │       └── db/migration/          # V1__baseline.sql ... (Flyway)
    └── test/
        ├── java/com/fieldsync/
        │   ├── sync/merge/            # pure unit tests, golden merge table
        │   ├── ...                    # module unit tests
        │   ├── integration/           # @SpringBootTest + Testcontainers PostgreSQL
        │   ├── repository/            # @DataJpaTest + Testcontainers
        │   ├── web/                   # @WebMvcTest slices + security tests
        │   └── arch/                  # ArchUnit module boundary tests
        └── resources/                 # test fixtures, SQL seeds for tests
```

### 12.3 Frontend structure

```text
frontend/
├── package.json / package-lock.json
├── angular.json
├── tsconfig*.json
├── .nvmrc / .node-version
├── public/                        # favicon, icons, manifest.webmanifest
├── ngsw-config.json               # generated/edited when PWA is added (M8)
└── src/
    ├── main.ts
    ├── styles.css                 # global tokens/reset/base styles
    └── app/
        ├── app.config.ts          # providers: router, http, interceptors, PWA
        ├── app.routes.ts
        ├── app.component.ts
        ├── core/
        │   ├── auth/              # AuthService, TokenStore, auth/refresh interceptors, guards
        │   ├── config/            # APP_CONFIG token, environment wiring
        │   ├── connectivity/      # ConnectivityService (online + reachability)
        │   ├── pwa/               # PwaUpdateService
        │   └── errors/            # ApiError, NetworkError, global error presentation helpers
        ├── shared/
        │   ├── ui/                # button, badge, banner, empty-state, dialog, skeleton
        │   └── pipes/             # relative time, status labels
        ├── features/
        │   ├── auth/              # login/register pages
        │   ├── workspaces/        # workspace shell, switcher, members
        │   ├── projects/          # project list/detail
        │   ├── work-items/        # list, detail page, form, card
        │   ├── sync-center/       # sync status, outbox/run diagnostics
        │   └── conflicts/         # conflict list, resolver, field comparison
        └── data/
            ├── local/
            │   ├── local-database.ts       # open, upgrade, versionchange/blocked handling
            │   ├── transaction.ts          # transaction helper
            │   ├── schema.ts               # store/index definitions + migrations
            │   └── repositories/           # projects, workItems, outbox, conflicts, syncState, workspaces, meta
            ├── sync/
            │   ├── sync-engine.ts          # run orchestration, triggers, single-flight
            │   ├── outbox/                 # coalescing, state machine, dependencies, backoff
            │   ├── pull/                   # paging, apply-page logic, cursor handling
            │   └── protocol/               # wire DTOs, mappers, error classification
            ├── api/                        # typed clients for auth, devices, workspaces, sync
            └── events/                     # LocalChangeBus, BroadcastChannel bridge
```

Tests sit beside their subjects as `*.spec.ts` (Vitest), with shared test utilities under `frontend/src/testing/` and browser-level tests in `e2e/`.

---

## 13. Authentication and authorization approach

### 13.1 Threat model summary

| Threat | Mitigation |
|---|---|
| Credential stuffing / brute force | Argon2id hashing, generic login errors, optional rate limiting, strong password policy, audit of failed logins |
| XSS stealing tokens or reading IndexedDB | Angular escaping, no unsafe HTML, strict CSP, no tokens in Web Storage, short-lived access tokens, HttpOnly refresh cookie; local data minimisation |
| CSRF on cookie endpoints | Same-origin, `SameSite=Lax`, CSRF double-submit token for refresh/logout, Origin verification |
| Refresh token theft | Rotation, reuse detection (revoke family), hashed storage, device binding, revocation |
| Stolen/revoked device | Device status check on refresh and sync, short access-token lifetime |
| Cross-workspace access (IDOR) | Server-side membership policy on every workspace-scoped request; workspace ID from path only |
| Local device access / shared browser | Data namespaced by user; logout clears data; documented limitation that IndexedDB is not encrypted; optional app lock is a separate future feature |
| Offline authorization drift | Local UI may show stale permissions, but every server request re-checks current membership and device state |
| Malicious/buggy client replaying or mutating operations | Idempotency key reuse detection, payload hash, server-side validation, base-version checks, stream lock and constraints |

### 13.2 Tokens, cookies, and sessions

| Item | Design |
|---|---|
| **Access token** | Self-issued JWT signed with an asymmetric key (ES256 or RS256; key pair from configuration, dev-generated). Claims: `sub` (userId), `did` (deviceId), `jti`, `iat`, `exp`, `iss`, `aud`. TTL 10–15 minutes. Kept **in memory only** on the client. Validated by Spring Security's resource-server support. |
| **Refresh token** | Opaque random 256-bit value. Sent only in an HttpOnly, Secure, `SameSite=Lax`, `Path=/api/v1/auth` cookie. Stored server-side as SHA-256 hash with `family_id`, `device_id`, `expires_at`, rotation links. TTL e.g. 30 days. Rotated on every refresh. |
| **Refresh rotation** | On refresh, lock the token row; if active, mark it used, issue a new token in the same family, return a new cookie. If an already-used/revoked token is presented, revoke the whole family and all sessions for that device family, audit it, and return `AUTH_REFRESH_REUSED`. |
| **Logout** | Revoke the refresh family, clear the cookie, clear the in-memory token. The client also clears local IndexedDB after checking pending changes and confirming with the user. Access tokens are stateless and remain valid until expiry (≤ 15 minutes) — an accepted trade-off of short TTLs; use device revocation when immediate cut-off is required (revoked devices fail the server's device check on sync even with an unexpired token). |
| **CSRF** | Cookie endpoints require the `X-XSRF-TOKEN` header matching the `XSRF-TOKEN` cookie (Spring Security `CookieCsrfTokenRepository`; Angular's XSRF support). `SameSite=Lax` and same-origin deployment are additional layers. Login/register are public but still same-origin and Origin-checked. |
| **Device binding** | `did` claim must match an `ACTIVE` device owned by the user. Refresh tokens are tied to a device. Revoking a device sets status `REVOKED`, revokes its refresh tokens, and causes sync requests to fail with `AUTH_DEVICE_REVOKED`; outstanding access tokens become unusable for sync because the device check fails. |
| **Signing keys** | Local: generated key pair stored outside git or provided via env. Production: secrets manager/rotation procedure. JWKS endpoint is not required for a single issuer/verifier, but the signing key id (`kid`) is included for future rotation. |
| **Passwords** | Argon2id via Spring Security's `Argon2PasswordEncoder` (BouncyCastle dependency), with parameters recorded in the encoding string. Password policy enforced at registration; never logged. |

```mermaid
sequenceDiagram
    autonumber
    participant U as User (Angular)
    participant API as Auth API
    participant DB as PostgreSQL
    U->>API: POST /auth/login (email, password, installId, device info)
    API->>DB: Load user, verify Argon2id hash
    API->>DB: Upsert device (user_id, install_id), create token family + refresh token hash
    API-->>U: 200 accessToken (memory) + user + deviceId, Set-Cookie refresh (HttpOnly, SameSite=Lax, Path=/api/v1/auth)
    U->>API: Optional POST /devices (Bearer, installId, name, platform) — upsert device, return deviceId
    Note over U,API: deviceId is stored in IndexedDB meta, sync requests send X-Device-Id. Later, access token nears expiry
    U->>API: POST /auth/refresh (cookie + X-XSRF-TOKEN)
    API->>DB: Lock token row, verify hash, not used/revoked, device active
    API->>DB: Mark used, insert rotated token (same family)
    API-->>U: 200 new accessToken + rotated refresh cookie
    Note over U,API: If an already-used token is presented
    API->>DB: Revoke family and audit
    API-->>U: 401 AUTH_REFRESH_REUSED
```

### 13.3 Offline authentication and session semantics

- **What is stored locally**: the access token is never persisted. A non-secret **session marker** (`userId`, email, display name, refresh-session expiry hint) is cached so the app knows who is signed in and can open offline. This marker is not a credential; it only gates local UI.
- **Offline restart**: the app opens using the cached session marker and IndexedDB data. It does not need an access token to read/write locally. On the next online run, it refreshes to get an access token before syncing.
- **Access-token expiry while online**: a 401 triggers a single-flight refresh. If refresh fails with 401/403 (session revoked/expired), the session becomes "re-authentication required"; local work stays intact and syncing pauses. After logging in again as the same user, pending operations resume (data is namespaced by `userId`).
- **Access-token expiry while offline**: irrelevant for local use; the refresh happens when connectivity returns.
- **Explicit logout**: requires an online refresh-cookie call to revoke server-side. Offline logout is still allowed locally after confirming that unsynced changes will be discarded (or offering export); the server-side refresh token is revoked on the next successful login or expiry, and the device can also be revoked from another device. The UI must state this clearly.
- **Pending changes at logout**: if the outbox is non-empty, show "You have N unsynced changes. Syncing is recommended. Logging out will discard them on this device." Options: Cancel, Sync now (if online), Export, Log out and discard. Never silently wipe.
- **Device revocation**: next request fails `AUTH_DEVICE_REVOKED`; app stops syncing, clears tokens, and tells the user to log in again (which registers a new device/session if allowed). Local unsynced changes cannot be uploaded from a revoked device; warn before discarding.
- **Membership removal**: `GET /workspaces` no longer lists the workspace, or sync returns `WORKSPACE_ACCESS_DENIED`. The client stops syncing it and purges its local data (including pending ops) for that workspace. This is a security boundary, so local data must not linger.
- **Offline permissions are stale by nature**: a user removed from a workspace can still see cached data until they reconnect. This is an accepted offline-first trade-off (the data was already on their device); it must be documented. Device-level remote wipe is not possible for IndexedDB; a production product may add server-side "revoke and purge on next contact".

### 13.4 Authorization model

| Action | Anonymous | Authenticated non-member | MEMBER | OWNER |
|---|---|---|---|---|
| Register / login / refresh | Yes (public) | — | — | — |
| Read/update own profile, manage own devices | No | Yes | Yes | Yes |
| List own workspaces | No | Yes | Yes | Yes |
| Create workspace | No | Yes | Yes | Yes |
| Read workspace, members | No | No | Yes | Yes |
| Push/pull/resolve in workspace | No | No | Yes | Yes |
| Create/edit/archive projects, create/edit/delete work items | No | No | Yes | Yes |
| Add/remove members | No | No | No | Yes |

- Roles are workspace-scoped. The same user can be OWNER in one workspace and MEMBER in another.
- The access policy is enforced in application services with the authenticated user ID and the workspace ID from the path; DTOs never dictate authorization scope. A non-member gets `403 WORKSPACE_ACCESS_DENIED` (or 404, if you prefer not to reveal workspace existence — be consistent; this design uses 403 for authenticated non-members).
- The owner cannot be removed; ownership transfer is out of scope for v1.
- Removing a member with assigned work items fails with `409 WORKSPACE_MEMBER_HAS_ASSIGNMENTS`; the owner must first reassign/unassign those items (which are normal synced operations).

### 13.5 Security configuration and headers

- Spring Security: stateless resource server for `/api/**`; CSRF enabled for cookie endpoints; CORS disabled/unneeded under same-origin (dev proxy and nginx handle same-origin); default headers (HSTS in production, `X-Content-Type-Options`, `X-Frame-Options`/frame-ancestors, referrer policy).
- CSP is served by the reverse proxy/nginx for the SPA; the API serves JSON. In dev, the Angular dev server does not enforce production CSP, so M8 verifies the production build under nginx.
- Rate limiting can be added later (e.g., login/refresh); if not implemented, it is documented as a production gap rather than pretended.
- Secrets: no secrets in `application.yml` committed to git; use environment variables with a `.env.example` listing names only. JWT signing keys, database passwords, and cookie settings differ per environment.

---

## 14. Testing strategy

### 14.1 Principles

- **Test behaviour and invariants, not implementation details.** The merge algorithm, retry state machine, and cursor rules are written as pure/deterministic units and tested exhaustively.
- **Use the real thing where semantics matter.** IndexedDB transaction behaviour is tested in a real browser; PostgreSQL locking/JSONB/constraints are tested in real PostgreSQL through Testcontainers. `fake-indexeddb` and H2 are never the final word on those semantics.
- **Every bug fix gets a regression test** that fails before and passes after. For sync bugs, reproduce the failure in a deterministic test (unit/integration/E2E) before fixing it.
- **Test failure paths as seriously as happy paths.** Retry, crash, duplicate, partial failure, and stale resolution are first-class test targets.
- **No flaky sleeps.** E2E waits are based on visible state (`data-testid`, ARIA state, network idle heuristics avoided for sync). Time-dependent logic uses an injected fake clock where possible.
- **Coverage is a guide, not a goal.** Target high coverage of merge, outbox, cursor, auth, and sync orchestration; do not chase a percentage on trivial DTOs.

### 14.2 Test pyramid and tools

| Level | Backend | Frontend |
|---|---|---|
| Pure unit | `ThreeWayMerge`, `FieldDiff`, `ConflictClassifier`, validators, snapshot mappers, outcome classification | Backoff calculation, changedFields computation, sync state reducers, formatters/validators, protocol mappers |
| Slice / component | `@WebMvcTest` controllers, validation, `SecurityFilterChain` rules, ProblemDetail mapping, ArchUnit | `TestBed` component tests with signal inputs/outputs; presentational components; smart components with mocked facades; `HttpTestingController` for services/interceptors |
| Persistence | `@DataJpaTest` + Testcontainers PostgreSQL: repositories, FKs, CHECKs, `FOR UPDATE`, JSONB, Flyway validate | `fake-indexeddb` for repository logic; real browser tests for transaction auto-commit, upgrade, `blocked`/`versionchange` |
| Integration | `@SpringBootTest` + Testcontainers: full push/pull/resolve flows, auth, transaction boundaries, OSIV off, concurrency | Sync engine with a fake API + real IndexedDB in the browser; multi-tab via browser contexts |
| End-to-end | API-level E2E through HTTP (optional); the main E2E is browser-driven | Playwright against the real stack (nginx + backend + PostgreSQL) with fault injection |

Backend tooling: JUnit Jupiter and Spring Boot Test (as provided by Boot 4.2), AssertJ, Mockito where interaction verification helps, Testcontainers PostgreSQL. Full-stack tests must not be annotated `@Transactional` when they verify commit/rollback, locking, lazy loading, or concurrency — the test transaction would hide the real behaviour. Clean up with truncation or fresh contexts instead.

### 14.3 Backend test layers

| Layer | What it proves | Why it matters |
|---|---|---|
| Merge unit tests (golden table) | Every row of the field truth table, explicit nulls, non-overlapping edits, identical edits, delete/update types, missing base, validation failure of merged snapshots | The merge engine is the most safety-critical pure logic; exhaustive cases are cheap here and expensive in production |
| Pure state/ordering helpers | Stream allocation rule ordering assumptions, cursor encode/decode/checksum/binding, conflict classification | Regressions in these helpers cause silent missed updates |
| Controller slice tests | Envelope validation, limits, protocol version rejection, status codes, ProblemDetail body, SerDe of records, auth failure shapes | Contracts must be stable and clear before clients depend on them |
| Security tests | 401 without token, expired token, revoked device, non-member access (IDOR) to every workspace endpoint, owner-only membership operations, refresh rotation/reuse, CSRF required for cookie endpoints, unknown/malformed JWT | Authorization bugs are the highest-impact defects; every endpoint gets a negative test |
| Repository tests | Composite FKs (project/workspace, assignee/member), enum CHECKs, unique operation id, partial indexes, `SELECT ... FOR UPDATE` behaviour, JSONB round-trip, revision lookup by `(entity, version)` | Database constraints and PostgreSQL semantics are part of correctness, not just storage |
| Migration tests | Flyway from empty DB to latest; upgrade from previous release schema; `ddl-auto=validate` passes | Broken migrations block deployment and can corrupt history |
| Service integration tests | Full push/pull/resolve through services and real DB: create/update/delete, three-way merge, conflict lifecycle, pull bootstrap/incremental, tombstones, cursor binding, replay after lost response, per-operation `REQUIRES_NEW` (one rejection does not roll back others), OSIV-disabled lazy failure | Proves the transaction boundaries and Hibernate behaviour the architecture depends on |
| Concurrency tests | Two threads push updates from the same base version → one applies, the other merges or conflicts; concurrent duplicate `operationId` → one effect; reader pulling while a writer holds the stream lock → never observes seq 11 before seq 10, and after commit receives both; optimistic-lock retry path; lock-timeout classification; deadlock-free consistent lock order | Distributed correctness cannot be proven by sequential tests; these are the tests that catch lost updates, double applies, and cursor gaps |
| Contract/API tests | OpenAPI snapshot generated and diffed; response DTO shapes validated | Keeps docs and clients honest across evolution |
| Architecture tests | ArchUnit module/layer dependency rules | Keeps the modular monolith from decaying into a ball of mud |

**Concurrency test design notes**

- Use an `ExecutorService` with separate threads/tasks, each entering a real service transaction; coordinate starts with `CountDownLatch`. Do not wrap the test in `@Transactional`.
- Assert final database state (entity version, revision count, `change_log` rows, ledger count) and returned outcomes, not thread scheduling.
- For the cursor/commit-order test, make one transaction hold the stream lock while a reader pulls, release/commit, then pull again and assert the earlier seq was never skipped.
- Clean data between tests deterministically (truncate tables or use unique workspaces per test) so tests can run in parallel later.

### 14.4 Frontend test layers

| Layer | What it proves | Why it matters |
|---|---|---|
| Pure unit tests | Diff computation, coalescing rules, backoff with jitter bounds using a fake clock/RNG, status derivation, error classification, validators, DTO→local mappers | Fast feedback for logic that is otherwise buried in async UI code |
| Component tests | Presentational rendering from signal inputs, emitted outputs, form validation messages, disabled/loading states, keyboard activation; smart components with mocked facades | UI regressions are caught without a full browser |
| Service/interceptor tests | `authInterceptor` attaches tokens only where allowed; 401 triggers exactly one refresh for N concurrent requests; failed refresh does not loop; errors normalise to `ApiError`/`NetworkError`; no automatic retry of sync POSTs | Auth/refresh races are a classic source of infinite loops and lost sessions |
| IndexedDB repository tests | CRUD + indexes + transactions with `fake-indexeddb`; record + outbox atomic commit; cursor + page atomic commit; failed transaction leaves no partial state | The local durability boundary is a transaction; it must be tested as one |
| Real-browser IndexedDB tests | Transaction auto-commit trap, upgrade/migration with existing data, `versionchange`/`blocked` between tabs, quota handling, multi-tab readwrite serialisation | These semantics differ from fake implementations or jsdom; only a real browser proves them |
| Sync engine tests | Full run with a programmable fake API + real IndexedDB: push→apply→pull, push-before-pull ordering, skip-if-pending, rebase on ACK, IN_FLIGHT reset on start, run-level backoff, single-flight lock, dependency unblocking, 401→refresh→continue, 403/purge, 410 resync | This is the client half of the distributed algorithm; deterministic fake-API tests can hit failure timing that E2E cannot |
| Accessibility checks | Automated axe scan on key pages (in E2E/component tests where feasible) plus manual keyboard/focus checks | Catches regressions in labels, contrast, dialog focus, and announcements |
| E2E (Playwright) | Real browser, real backend, real PostgreSQL, real service worker/nginx, real IndexedDB persistence across restarts, multi-device/multi-tab | Only this proves the whole system actually works as a user experiences it |

### 14.5 End-to-end scenarios

Each scenario runs against the real stack (built frontend served by nginx with the service worker, backend, PostgreSQL). "Device" means a separate Playwright browser context with its own storage.

| ID | Scenario | What it proves | Why it matters |
|---|---|---|---|
| E2E-01 | Create a project and work item offline → reconnect → sync | Offline write durability, outbox, automatic trigger, push/pull, badge transitions Synced | The core product promise |
| E2E-02 | Edit a previously synced record offline → sync | Base snapshot/changedFields computation are correct for updates, not just creates | Most real work is edits |
| E2E-03 | Delete a record offline → sync → second device sees it removed | Tombstone creation, sync, and pull application | Deletes are where naive sync resurrects data |
| E2E-04 | Two devices edit different fields of the same record → both sync | Field-level three-way merge; no false conflict; both devices converge | Demonstrates why field-level merge matters |
| E2E-05 | Two devices edit the same field → conflict appears → user resolves | Conflict detection, server conflict record, resolver UX, resolution→pull convergence on the other device | The central multi-device workflow |
| E2E-06 | Device A deletes offline while Device B updates; A syncs then B syncs | `DELETE_UPDATE` conflict, both options (delete anyway / keep server) | Delete/update races are common and destructive if mishandled |
| E2E-07 | Device A updates offline while Device B deletes; A syncs | `UPDATE_DELETE` conflict, restore vs accept deletion | Prevents silent loss of an offline edit or accidental resurrection |
| E2E-08 | While the resolver is open, another device updates the record → user submits | `409 CONFLICT_RESOLUTION_STALE`, resolver refreshes with the latest server value, conflict stays open | Prevents resolving against stale context |
| E2E-09 | Push reaches the server and commits, but the response is dropped; client retries | Ledger returns the original result; exactly one version increment, no duplicate record/op | Proves effectively-once behaviour across the most dangerous crash window |
| E2E-10 | Go offline, make changes, close and reopen the browser (persistent profile) | IndexedDB persistence, startup trigger, queue survives restart | "Persists after restart" requirement |
| E2E-11 | Server returns 503 for a period, then recovers | Run-level backoff with jitter, no data loss, sync resumes automatically or via manual retry | Outage behaviour |
| E2E-12 | Fire two identical push batches concurrently (duplicate requests) | Ledger + lock + PK produce one effect; both callers get consistent results | Duplicate prevention under real concurrency |
| E2E-13 | Batch with an invalid/rejected op plus valid ops | Valid ops apply, rejected op becomes Failed, dependents blocked, Sync Center explains | Partial batch failure semantics |
| E2E-14 | Offline refresh/deep link on a record URL | Service worker serves app shell; router + IndexedDB render data without a token or network | Proves the PWA + local data architecture, not just an open tab |
| E2E-15 | Browser tab closes/crashes during a sync run, then reopens | `IN_FLIGHT` ops reset, retries idempotent, cursor/data remain consistent | Recovery after application termination |
| E2E-16 | Two tabs edit the same local DB offline while online sync is triggered | Single sync run via Web Lock, shared outbox, no duplicate ops, both tabs refresh and converge | Multi-tab correctness |
| E2E-17 | Seed ~5,000 records; initial bootstrap is interrupted by going offline, then resumed | Paged bootstrap, cursor checkpoint per page, progress UI, resumability, performance target | Large initial sync and checkpointing |
| E2E-18 | Create a project and work item offline; force the project create to be rejected; then fix the project | Dependency blocking, visible failure, unblocking after the parent succeeds | Dependent operations |

Additional scenarios are covered at integration/E2E-API level (faster and less flaky): cursor/commit-order race with a concurrent writer, transient per-op `RETRY` exhaustion, `RESYNC_REQUIRED`, device revocation, membership removal + purge, token/refresh failure modes, storage quota, and blocked IndexedDB upgrade across old/new app versions.

---

## 15. Production simulation and debugging playbook

### 15.1 Simulation lab

The lab exists so failures are **reproducible** instead of anecdotal.

| Tool / mechanism | Simulates | How |
|---|---|---|
| Playwright `context.setOffline(true/false)` | Complete browser network loss/restoration | Toggle around actions; assert offline banner and queued status; restore and await sync |
| Chrome DevTools Protocol via Playwright (`Network.emulateNetworkConditions`) | Slow 3G/latency, low bandwidth, high packet loss | Throttle during bootstrap/push to expose timeouts, partial reads, and slow UI states |
| Playwright `page.route` / `context.route` | Request aborts, delayed responses, server errors, lost responses after commit | Forward with `route.fetch()`, then abort/delay the response to simulate "server processed, client never knew" |
| Persistent browser context | Browser/app termination and restart with IndexedDB intact | Launch with `launchPersistentContext(userDataDir)`; close and reopen between steps |
| Multiple browser contexts | Multiple devices/clients | Separate contexts for Device A/B/C; same user or different users |
| Toxiproxy (chaos Compose profile) | Real network faults between the browser/nginx and backend: latency, bandwidth cuts, timeouts, connection resets | Proxy `/api` traffic through Toxiproxy when the chaos profile is active |
| Backend `chaos` Spring profile (test-only) | Deterministic server-side faults: fail before commit, fail after commit, delay, return 503/429, expire token, exhaust lock-retry budget | A servlet filter/bean active only under the `chaos` profile, keyed by test headers; refuses to start with a prod profile; never deployed |
| `docker compose stop/start`, kill -9 | Backend/DB outage, mid-request crash | Stop the backend or DB during a sync run, then restart; verify retry and recovery |
| Seeding/load helpers | Large queues (1,000+ ops), large datasets (5,000+ records), many conflicts | Scripts that write IndexedDB records/outbox directly for sync tests or drive the API; measurement recorded in M7 |
| SQL assertions | Ground truth after failure | Verify entity versions, revision counts, ledger rows, change_log continuity (no gaps), tombstones |

**Safety rules**: the chaos profile is local/test-only, bound to localhost/Compose networks, and fails fast if `SPRING_PROFILES_ACTIVE` includes both `chaos` and `prod`. Fault injection must not exist in production builds/profiles. Test data uses synthetic users and content.

### 15.2 Systematic debugging methodology

When a sync failure is reported (or suspected), follow the same loop every time:

1. **Reproduce with an ID.** Name the scenario (e.g., `E2E-09`) and reproduce it deterministically. Capture the client `syncRunId`, `deviceId`, `workspaceId`, affected `operationId`/entity ID, cursor, and local timestamps.
2. **Follow one operation through six checkpoints.**
   - (a) Client: outbox row (state, attempts, operationId, baseVersion, dependsOn) and local record (`data`, `base`, `baseVersion`, `syncStatus`).
   - (b) Wire: Network panel/HAR/Playwright trace — exact request/response, status, retries.
   - (c) Server entry: logs by `traceId`/`operationId`; auth/device/workspace checks.
   - (d) Server DB: `sync_operations` row (result, request hash, response), `sync_conflicts`, entity version, `record_revisions`, `change_log`, `sync_streams`.
   - (e) Server exit: response content; transaction commit/rollback in logs.
   - (f) Client apply + pull: outbox after apply, record/base, conflict store, cursor, next pull page.
3. **Check invariants I1–I12** (§8.2) and identify the first one broken. Fixing symptoms downstream of the first broken invariant creates new bugs.
4. **Answer the six questions** (what happened, why, how detected, how recovered, how prevented, how tested) in an incident note or postmortem.
5. **Write the regression test at the lowest level that reproduces the root cause** (pure unit if possible, integration if transaction/lock/IDB semantics are involved, E2E if it requires the full browser stack).
6. **Review the fix against adjacent failure windows** (e.g., if a fix touches applying push results, check crash before/after the apply transaction).

### 15.3 Failure playbook

| Scenario | What happened / why | Detect | Recover | Prevent | Test |
|---|---|---|---|---|---|
| Offline create never appears on the server | Either no outbox op was enqueued (transaction bug), sync never triggered, or auth blocked silently | Sync Center pending count; outbox row; server logs | Inspect outbox; trigger sync; fix trigger/auth issue; retry | Same-tx record+outbox writes; connectivity + startup triggers; visible auth-expired state | Repository atomicity test; E2E-01 |
| Duplicate record/version after retry | Request committed, response lost, retry applied again because no ledger/different opId | Two versions/revisions for one operation; ledger missing/duplicate; field duplicates | Stop retry; compare ledger/revisions; merge/repair via normal correction operation | Ledger insert in same tx; immutable opIds; double-check after lock | E2E-09, concurrent duplicate integration test |
| Same-field edits silently overwritten | Whole-record overwrite or LWW used instead of three-way merge | Audit trail/versions show both edits; user reports lost text; missing conflict row | Restore from `record_revisions`; issue corrective edit | Base snapshots + field-level merge + conflicts; no client-clock LWW | Golden merge table; E2E-05 |
| Update lost after cursor passes it | Naive sequence allocation (BIGSERIAL) or timestamp cursor skipped an uncommitted lower seq | Device stays stale though server version is higher; gap analysis in change_log | Reset that device's cursor and bootstrap; refresh it | Stream row lock around allocation + commit; test commit-order property | Cursor/commit-order concurrency test; E2E-17 variant |
| Sync stuck in "syncing"/duplicate syncs across tabs | Two triggers/tabs ran concurrently; in-memory mutex not shared across tabs; IN_FLIGHT left behind after crash | Overlapping requests in logs; duplicate processing attempts; IN_FLIGHT rows at startup | Reload; startup resets IN_FLIGHT; rely on idempotency | Web Locks; BroadcastChannel; reset IN_FLIGHT on every run start | Multi-tab E2E-16; sync engine unit tests |
| Conflict cannot be resolved; keeps returning stale | Another device kept updating the entity; resolver submits old `expectedEntityVersion` | `409 CONFLICT_RESOLUTION_STALE` in network/logs; conflict server snapshot older than current | Refresh resolver with latest server snapshot; reapply intent; resolve | Version check on resolve; return latest snapshot; conflict remains OPEN | E2E-08 |
| Pending changes vanish after app update / second tab | IndexedDB upgrade blocked by old tab, or destructive migration, or wrong DB deleted | `blocked` event, version error, empty outbox unexpectedly, migration logs | Keep old DB intact; close old tabs; re-run non-destructive migration; restore from export if offered | Non-destructive versioned migrations; `versionchange` handling; migration tests; update prompt when idle | Upgrade/blocked browser tests; E2E-14/15 variants |
| Auth expired offline, user cannot sync on reconnect | Refresh failed due to revoked/expired session while UI assumed still authenticated | 401/problem code in logs; banner state; local session marker | Re-authenticate as same user; pending ops resume; refresh single-flight | Distinguish offline from auth failure; preserve queue on session expiry; proactive refresh when online | Interceptor/service tests; E2E auth cohort |
| Storage quota exceeded mid-edit | Device storage full / browser quota; write transaction aborts | `QuotaExceededError`; failed local write surfaced; `storage.estimate()` near quota | Free space; retry; sync to drain; warn user before blocking | Persist request, size limits, sync eagerly, storage indicator, handle quota errors | Browser storage test with mocked/filled quota |
| Workspace access removed while offline | Membership revoked remotely; stale local data still visible offline | 403 on pull/push; workspace missing from refreshed list; audit event | Stop sync, purge workspace local data (including pending ops), inform user | Server-side access checks every request; client purge flow; document offline staleness | Security integration tests; membership-removal E2E/API test |
| Backend transient failure causes whole batch loss | Batch-level transaction or client marks ops failed on 5xx | 5xx logs; none of the ops present in ledger after recovery; outbox in wrong state | Retry from outbox; replay batch | Per-op transactions + results; treat 5xx/network as run-level transient | Partial-failure integration test; E2E-11/E2E-13 |

---

## 16. Docker and local development environment

### 16.1 Services and profiles

| Service | Image / build | Purpose | Notes |
|---|---|---|---|
| `db` | `postgres:18.x-alpine` (exact tag pinned in M0) | Primary database | Credentials from `.env`; named volume `pgdata`; healthcheck `pg_isready`; no init scripts — Flyway owns the schema |
| `backend` | Multi-stage Dockerfile: Maven build + Temurin 25 JRE runtime | API server (full-stack/E2E profiles) | Non-root user; reads env config; waits for DB health; Flyway migrates at startup; management port not publicly exposed |
| `web` | Multi-stage Dockerfile: Node 24 build (`ng build`) → nginx | Serves the production SPA with service worker and CSP; proxies `/api` to `backend` | Same-origin topology identical to production; the nginx config is the one tested by E2E |
| `toxiproxy` | Official Toxiproxy image (optional `chaos` profile) | Network fault injection for the simulation lab | Only in the `chaos` profile; `web` routes API through it when enabled |
| `adminer` (or pgAdmin) | Optional `tools` profile | Inspect the database during development and debugging | Never part of default startup |

The current Compose file (`infra/compose/compose.yaml`) starts only the `db` service; the backend and frontend run locally through `make dev` until the full-stack profile is added.

**Two ways to work**

1. **Daily development (fast feedback)**
   - `docker compose up -d db` for infrastructure only.
   - Backend runs locally via Maven Wrapper (`local` profile) for fast restart/debugging.
   - Frontend runs via `ng serve` with a proxy config mapping `/api` → `http://localhost:8080`, so cookies stay first-class and the app is at `http://localhost:4200`.
   - Tests: backend uses Testcontainers (reuses the local Docker daemon); frontend unit tests use Vitest; E2E uses the full stack.
2. **Full-stack / E2E (`full` profile)**
   - `docker compose --profile full up --build` starts `db`, `backend`, and `web`; the app is served at `http://localhost:4200` through nginx, which is the only public entry point. PostgreSQL and the backend are reachable only on the Compose network (optionally bind backend to localhost for debugging).
   - The service worker and CSP only work as intended in this production-style build, so E2E and PWA tests use it.
   - The `chaos` profile adds Toxiproxy and switches the nginx upstream; the backend runs with the `chaos` Spring profile for deterministic server-side faults.

### 16.2 Configuration and secrets

- `.env.example` documents every variable name with safe local defaults (no real secrets); `.env` is git-ignored. Variables: Postgres user/password/database/port, backend port, JWT signing key/key files (dev-generated), cookie `Secure` flag, management port, `APP_CONFIG`-equivalent limits if needed, `SPRING_PROFILES_ACTIVE`.
- `application.yml` stores non-secret defaults and environment-variable placeholders. `application-local.yml` holds local-only settings (verbose SQL logging, dev CORS-free proxy assumptions). No production profile is committed with secrets.
- Frontend runtime configuration uses relative `/api` URLs (same origin), so no per-environment API URL is baked into the bundle. Build-time configuration is limited to non-secret values.
- JWT dev keys are generated once by a script into an ignored directory; CI generates ephemeral keys. Production uses a secrets manager or mounted secret files.

### 16.3 Database lifecycle

- Flyway runs automatically at backend startup (`validate` + `migrate`); Hibernate only validates. In tests, Testcontainers starts a fresh PostgreSQL, runs Flyway, then runs tests.
- Seed data for demos (two users, a shared workspace, sample projects/work items) is applied by a dev/test-only script after migrations. It is not placed in `docker-entrypoint-initdb.d`, because the schema is owned by Flyway.
- Resetting local data: `docker compose down -v` removes the volume (explicitly destructive, dev only). Local browser data is cleared through the app's "Reset local data" flow or DevTools.

### 16.4 Continuous integration (GitHub Actions)

| Job | Steps | Gate |
|---|---|---|
| Backend | Checkout, set up Temurin 25, cache Maven, `./mvnw verify` (unit + slice + repository + integration + concurrency tests with Testcontainers; ArchUnit; OpenAPI snapshot export) | Must pass |
| Frontend | Set up Node 24, `npm ci`, lint, unit/component tests (`ng test --watch=false` with Vitest), production build with bundle budgets, optionally OpenAPI type drift check | Must pass |
| E2E | Build images, start the `full` stack (db, backend, web), wait for health, run Playwright scenarios, upload traces/videos on failure, collect backend logs | Must pass for the agreed E2E suite |
| Security/deps | `npm audit`/dependency check for high/critical runtime issues, secret scan | High/critical fails or requires documented exception |
| OpenAPI/docs | Diff exported `openapi.json` against committed snapshot; docs link check if practical | Must be up to date |

- Branch protection on `main`: PR required, CI required, at least one review, no direct pushes. Small commits with clear messages (Conventional Commits recommended).
- PR template asks: what changed, why, which invariants/tests cover it, failure modes considered, and whether docs/ADRs were updated.
- Caching keeps Maven/npm fast; Playwright browsers are cached by version. Testcontainers works on `ubuntu-latest` because Docker is available.

---

## 17. Milestones and engineering guide

This section is the delivery plan for the application. Each milestone states its objective, the concepts involved, the deliverables, how the work is verified, and its definition of done. The concept maps in §17.4–17.5 connect each topic to where it is used in the codebase and include practice suggestions; readers who want to study the repository can follow them alongside the implementation.

### 17.1 Delivery process

Every milestone follows the same cycle, and every meaningful feature follows the same ten steps:

1. **State the objective** and why it matters for the system.
2. **Review the concepts and constraints** involved, including the relevant runtime behaviour underneath the framework.
3. **Confirm the architectural decisions** and alternatives/trade-offs (add or update an ADR when a decision changes).
4. **Define contracts and invariants** (edge cases, failure windows, data shapes) before implementation.
5. **Break the work into small tasks** with clear completion criteria.
6. **Implement one meaningful feature at a time.**
7. **Write and run tests** at the appropriate layers.
8. **Review the implementation** against the checklist in §19.
9. **Record deliberate simplifications** and follow-up improvements.
10. **Update documentation** (ADRs, engineering notes, runbooks, OpenAPI) where behaviour or decisions changed.

**Implementation focus**: the correctness-critical parts — the merge algorithm, stream locking and ledger logic, the IndexedDB transaction wrapper and migrations, the outbox state machine with coalescing and rebasing, pull page/cursor atomicity, and the conflict resolver — are built and reviewed incrementally. Each has a written contract, focused tests, and a review before dependent work starts.

A milestone can be split into sub-milestones (for example, M3–M4 are the heaviest), but the order is intentional: the server-side protocol and its tests exist before the offline client, so client work is built against a proven contract.

### 17.2 Milestone overview

| Milestone | Theme | Key concepts | Primary deliverable |
|---|---|---|---|
| **M0** | Compatibility spikes and baseline ADRs | JVM/Java 25, Boot 4 lifecycle, Angular 22 CLI, browser capabilities, verifying claims with official docs | Proven toolchain + ADR-0001, no product code |
| **M1** | Foundations and CI | Browser/app architecture, Angular bootstrap/DI/CSS, Spring Boot auto-config, Docker, Flyway, Git/CI | Walking skeleton, dev environment, CI green |
| **M2** | Identity, devices, workspaces (online) | HTTP lifecycle, tokens/cookies/CSRF, Spring Security, MVC, validation, routing, guards, Reactive Forms, interceptors | Secure auth + workspace foundation with tests |
| **M3** | Sync core on the server | Transactions, Hibernate persistence context, locking, isolation, idempotency, three-way merge, cursor correctness, Testcontainers | Push/pull/resolve API + merge engine + concurrency tests |
| **M4** | Local database and online-mode UI via sync | IndexedDB internals, transaction atomicity, repositories, Signals/RxJS split, facades, components | Local DB + sync client + project/work item UI |
| **M5** | Offline writes, outbox, connectivity, retries | Offline-first flow, outbox state machine, coalescing/immutability, dependencies, RxJS streams, backoff, Web Locks | Full offline CRUD + automatic sync |
| **M6** | Conflicts and deletion reconciliation | Conflict semantics, stale resolution, high-stakes UX, advanced forms, accessibility, tombstones | Conflict Center + resolver + delete/update flows |
| **M7** | Bootstrap, resync, crash recovery, scale | Checkpoints, retention, resync, performance measurement, query plans, load | Paged/bootstrap/resync, recovery tests, performance baseline |
| **M8** | PWA hardening, session/security edge cases, storage lifecycle | Service worker lifecycle, storage quota/eviction, DB migrations across app versions, offline auth, CSP/XSS/CSRF | Offline launch, update flow, security review |
| **M9** | Production simulation, observability, release readiness | Observability, chaos engineering, debugging method, a11y/performance audits, release/rollback, operational documentation | Chaos lab, metrics/logs, docs/runbook, final review |

### 17.3 Milestone details

#### M0 — Compatibility spikes and baseline decisions (completed 2026-12-22)

- **Objective**: Prove the chosen versions and risky integrations work together before building features.
- **Key concepts**: Java 25 (LTS, records/sealed types/pattern matching; preview features excluded), Spring Boot 4.2 lifecycle and modular starters, Angular 22 CLI defaults (standalone, zoneless, OnPush, Vitest), service worker and IndexedDB capabilities, versioned documentation and migration guides.
- **Delivered** (throwaway spikes under `spikes/`): (1) Boot 4.2.1 + Java 25 + PostgreSQL 18.7 in Compose + Flyway + JPA validate + Testcontainers test; (2) JSONB revision round-trip with Hibernate 7.4.18 + Jackson 3.1.9; (3) Angular 22 production build with service worker launching offline; (4) real-browser checks of IndexedDB transaction auto-commit; (5) ADR-0001 with exact pinned versions and evidence.
- **Verification**: backend `./mvnw -B test` → 3 tests passed (Testcontainers PostgreSQL 18.7, JSONB round-trip, `@Version`, Java 25 features); Compose run → `/actuator/health` UP; IndexedDB Playwright suite → 3 tests passed; Angular Vitest → 2 tests passed; production build + PWA Playwright offline check → 1 test passed (initial bundle 134.14 kB raw / 39.60 kB transfer). Full commands and outputs are in `docs/adr/0001-tech-baseline.md` and `spikes/README.md`.
- **Outcome**: every risky integration is proven; the baseline is pinned (Boot 4.2.1, Hibernate 7.4.18.Final, PostgreSQL 18.7 image digest, Angular 22.3.x, Node 24.19.0) and reflected in §0 and ADR-0001.

#### M1 — Foundations and CI (completed 2026-12-22)

- **Objective**: A deployable skeleton, development environment, and automated checks before feature work.
- **Key concepts**: how a browser loads a web app; client-server basics; Angular standalone bootstrap/providers/DI/components/lifecycle; modern CSS tokens and responsive layout; Spring Boot auto-configuration and application lifecycle; Actuator; Docker Compose; Flyway baseline; Git workflow and CI.
- **Delivered**:
  - **Backend** (`backend/`): Spring Boot 4.2.1 on Java 25; `/api/v1/ping`; Actuator `health`/`info`; RFC 9457 `ApiExceptionHandler` with stable `code`, `timestamp`, field `errors`, and safe 500 responses; injected UTC `Clock`; Flyway `V1__baseline.sql` (`users`); Hibernate `validate`; OSIV off; environment-overridable config; Testcontainers wired to the pinned PostgreSQL 18.7 image.
  - **Frontend** (`frontend/`): Angular 22 standalone/zoneless shell with skip link, header/main/footer landmarks, lazy `/` overview and `**` 404 routes with titles, light/dark design tokens, responsive layout, `/api` dev proxy, and initial/component-style budgets.
  - **Local tooling**: `infra/compose/compose.yaml` (PostgreSQL 18.7 on host port 5433); `Makefile` (`dev`, `db-up`, `db-down`, `test`, …); `scripts/dev.sh` and `scripts/java-env.sh`; `.env.example`.
  - **CI**: `.github/workflows/ci.yml` with backend (Temurin 25, Maven cache, `./mvnw -B verify`) and frontend (Node from `.nvmrc`, `npm ci`, tests, production build) jobs.
  - **Documentation**: README quick start/roadmap and ADR-0002.
- **Verification**: backend `./mvnw -B verify` → 9 tests passed (context/migration, ping, actuator, problem-detail paths, validation, no-leak 500); frontend Vitest → 6 tests passed across 4 files; production build initial bundle 216.49 kB raw / 60.99 kB transfer; `scripts/dev.sh` verified with `/api/v1/ping` direct, `/api/v1/ping` through the Angular proxy, `/actuator/health`, and clean shutdown of backend and frontend.
- **DoD**: met — one command starts the DB, backend, and frontend; tests and budgets run in CI; the shell renders at desktop and mobile widths. See ADR-0002 for the decisions and consequences.

#### M2 — Identity, devices, workspaces (online) (completed 2026-12-23)

- **Objective**: Secure accounts, sessions, devices, workspaces, and the frontend auth/navigation foundation.
- **Key concepts**: HTTP request lifecycle (DNS/TLS/headers/cookies/status, same-origin), JWT access tokens vs refresh tokens, rotation/reuse detection, Argon2id, CSRF vs XSS, Spring Security filter chain and resource server, Spring MVC, JPA relationships/constraints, Bean Validation, ProblemDetail; Angular DI, functional interceptors, single-flight refresh, guards, router inputs, lazy routes, typed Reactive Forms.
- **Delivered**:
  - **Backend** (`auth/`, `workspace/`, `common/audit/`, `V2__identity_and_workspaces.sql`): accounts with Argon2id passwords and timing-equalised login failures; RS256 access JWTs with issuer/audience/account/device validation; opaque rotating refresh tokens (hashed, single-use, family revocation on reuse) delivered in an HttpOnly cookie scoped to `/api/v1/auth`; CSRF protection only on refresh/logout with a readable `XSRF-TOKEN` cookie; ProblemDetail 401/403 responses from the filter chain; device registration/listing/revocation with a partial unique index for one active device per user+install; workspace creation, membership listing, owner-only add-by-email and removal with non-member indistinguishability; independent-transaction audit events for security-relevant actions.
  - **Frontend** (`core/auth`, `core/http`, `core/workspaces`, `features/auth`, `features/workspaces`): signal-based `AuthService` with in-memory access token, single-flight `refreshAccessToken`, and app-initializer `restoreSession`; `apiErrorInterceptor` → `authInterceptor` chain with one-time 401 refresh-and-replay; guards for auth/guest/workspace/workspace-entry; typed Reactive Forms for login and registration with accessible validation and server-error alerts; workspace shell with switcher, create-workspace form, account display and sign-out; workspace overview with members list and owner-only add/remove (inline confirmation); install-id and device-description service backed by localStorage with in-memory fallback.
  - **Docs**: ADR-0003; README quick start and baseline updated.
- **Verification**: backend `./mvnw -B verify` → **24 tests passed** (7 application/security basics, 3 error-handling, 10 auth flows, 4 workspace access); frontend Vitest → **36 tests passed** across 11 files; production build initial **288.00 kB raw / 78.80 kB transfer** (within budgets); live dev-stack smoke via the Angular proxy: register `201` → workspace list `200` → refresh with cookie + CSRF `200` (rotated token) → create workspace `201` → `/login` serves the SPA.
- **DoD**: met — two users can register, sign in, own/share a workspace, and perform owner/member operations; all endpoint security tests pass; tokens are never written to Web Storage. See ADR-0003 for the design and trade-offs.

#### M3 — Synchronization core on the server

- **Objective**: Implement and prove the sync protocol, merge engine, idempotency, ordering, and conflict persistence before any offline client exists.
- **Key concepts**: REST sync API design; transaction boundaries and Spring proxies; Hibernate persistence context, entity lifecycle, dirty checking/flush timing, lazy/eager loading with OSIV off; isolation levels and what they do/do not guarantee; optimistic `@Version` and pessimistic `FOR UPDATE`; commit-ordered sequence allocation; idempotency ledger; three-way merge; revision history; tombstones; cursor pull; PostgreSQL constraints/indexes; Testcontainers and meaningful concurrency tests.
- **Deliverables**: sync schema (`projects`, `work_items`, `record_revisions`, `change_log`, `sync_streams`, `sync_operations`, `sync_conflicts`, `audit_events`); entity handlers; push/pull/resolve endpoints; `ThreeWayMerge` + conflict classifier (pure); ledger; JSONB revision persistence; OpenAPI snapshot; HTTP collection (Bruno/curl/REST Client) demonstrating operations, merges, conflicts, duplicates, and pulls; metrics/logging hooks.
- **Verification**: golden merge table; repository constraints/locking; integration push/pull/resolve; concurrent duplicate and same-base updates; cursor commit-order test; migration tests; security tests; ArchUnit boundaries.
- **Core implementation work**: merge algorithm, stream locking/seq allocation, ledger logic, and the concurrency tests.
- **DoD**: scripted HTTP clients can simulate two devices creating, merging, conflicting, deleting, and replaying operations with correct DB state; all tests pass in CI. *(May be split into M3a protocol/merge and M3b concurrency/hardening.)*

#### M4 — Local database and online-mode UI through sync

- **Objective**: Build the IndexedDB data layer and the first UI flows using the real sync protocol (network assumed for now).
- **Key concepts**: browser storage comparison (LocalStorage/SessionStorage/IndexedDB/Cache API); IndexedDB stores/indexes/versioned upgrades/transaction auto-commit; typed wrapper and repositories; Signals vs RxJS; facades and smart/presentational components; Reactive Forms; local queries.
- **Deliverables**: `LocalDatabase` + transaction helper + schema/migrations v1; repositories for projects, work items, outbox, conflicts, sync state, workspaces, meta; `LocalChangeBus` + BroadcastChannel bridge; typed API clients; sync engine with bootstrap pull, push-after-write, and incremental pull; project/work item pages with list/detail/edit, delete, filters, validation, and sync badges; login-to-first-sync flow.
- **Verification**: fake-IDB repository tests; real-browser transaction/upgrade tests; sync engine tests with a programmable fake API; interceptor/service/component tests; first E2E: create/edit online, reload, data persists and is served through sync.
- **Core implementation work**: the IndexedDB wrapper and one full repository, atomic record+outbox write, first signal-based store and form.
- **DoD**: data flows UI → IndexedDB → sync → server → IndexedDB → UI without direct HTTP reads in components; local persistence works across reload.

#### M5 — Offline writes, outbox, connectivity, and retries

- **Objective**: Deliver the core offline-first experience: durable writes offline, automatic sync on reconnect, safe retries, and multi-tab coordination.
- **Key concepts**: offline save flow; outbox state machine; coalescing only unattempted ops; immutability and rebase on ACK; dependent operations; RxJS connectivity streams with `merge`/`debounceTime`/`distinctUntilChanged`; retry classification and exponential backoff with jitter; Web Locks and BroadcastChannel; single-flight sync; crash reset of `IN_FLIGHT`; UI state for Pending/Blocked/Retrying.
- **Deliverables**: full outbox state machine and scheduler; connectivity/reachability service; all triggers; run-level and op-level backoff using injected `CLOCK`; dependency chains and blocking; offline CRUD across UI; global banner, record badges, Sync Center v1 (pending/retry/manual sync/recent runs); multi-tab single-flight.
- **Verification**: outbox unit/property tests; sync engine fake-API tests for ordering, rebase, dependencies, retries, startup reset; E2E-01, E2E-02, E2E-09, E2E-10, E2E-11, E2E-12, E2E-16, plus non-overlapping merge (E2E-04).
- **Core implementation work**: outbox transitions, coalescing/rebase function, connectivity stream, Web Lock integration, retry scheduler.
- **DoD**: a user can work entirely offline, restart, reconnect, and see everything sync with no duplicates; failure injection for 5xx/offline/lost responses behaves as specified.

#### M6 — Conflicts and deletion reconciliation

- **Objective**: Handle divergence between devices explicitly and safely, including deletes.
- **Key concepts**: conflict types (`FIELD_UPDATE`, `DELETE_UPDATE`, `UPDATE_DELETE`); stale resolution semantics; tombstones; designing high-stakes decisions; advanced Reactive Forms; accessible dialogs (focus trap, Escape, restore focus, `aria-live`); destructive-action UX.
- **Deliverables**: conflict store/facade; conflict list and count; record conflict banner; resolver UI showing base/local/server per field with keep-local/keep-server/edit; delete/update resolution flows; stale-resolution handling (409 + refresh); tombstone application on pull and local delete handling; idempotent resolution from the client; conflict audit surfaced in Sync Center.
- **Verification**: component tests for field comparison/dialog focus; fake-API tests for conflict states and stale resolution; E2E-03, E2E-05, E2E-06, E2E-07, E2E-08; accessibility checks for keyboard flow.
- **Core implementation work**: resolver form/state logic, delete/update choice handling, stale refresh flow, accessible dialog behaviour.
- **DoD**: every conflict type can be created in a scripted scenario and resolved or cancelled without losing either side unintentionally; other devices converge after resolution.

#### M7 — Bootstrap, resync, crash recovery, and scale

- **Objective**: Make correctness and performance hold for large data, interrupted bootstrap, long offline periods, and partial failures.
- **Key concepts**: checkpoints and resumable bootstrap; `RESYNC_REQUIRED` and full resync; partial batch failures and permanent failures; retention and `device_sync_state`; repair/rebuild of denormalised status; batch/page sizing; EXPLAIN/ANALYZE, N+1 elimination; bounded logs/queues; measuring load.
- **Deliverables**: paged bootstrap with progress and resume; cursor reset/resync orchestration that never overwrites pending work; permanent-failure UI with edit/resubmit/discard; dependent blocking at UI level; `device_sync_state` updates and documented retention policy; status repair pass; load/seed scripts; query-plan fixes and index tuning; documented performance baseline against NFR targets.
- **Verification**: E2E-13, E2E-15, E2E-17, E2E-18; cursor/commit-order concurrency test; resync tests; 1,000-op push and 5,000-record bootstrap measurements; `EXPLAIN` evidence for pull/bootstrap/list queries.
- **Core implementation work**: page apply + cursor transaction, resync decision logic, one query-plan investigation and fix.
- **DoD**: interrupted bootstrap resumes with no missing or duplicated data; large queue sync meets the baseline or deviations are explained; no unexplained N+1 indexes missing on core queries.

#### M8 — PWA hardening, offline auth edge cases, and security review

- **Objective**: Make the installed app lifecycle and security/session edge cases production-worthy.
- **Key concepts**: service worker lifecycle, precache/update/activation, cache pitfalls; storage quota/persistence/eviction; IndexedDB migrations across app versions, `versionchange`/`blocked` with old tabs; offline session semantics, revoked devices, refresh expiry; CSP, CSRF, XSS, token storage, IndexedDB sensitivity; threat modelling.
- **Deliverables**: Angular service worker configured for app shell only (no `/api` caching); offline launch and deep links; "new version available" flow that waits for idle/safe state; migration/old-tab handling with user guidance; quota handling and storage indicator; logout-with-pending-changes flow; session-expired and device-revoked flows keeping the queue; membership-removal purge; nginx CSP/security headers; threat model/security checklist.
- **Verification**: E2E-14 (offline deep link/reload), online/offline auth-refresh scenarios, revoke-device and remove-member API/E2E tests, blocked-upgrade and old-tab browser test, CSP verification in the nginx build, upgrade migration tests.
- **Core implementation work**: SW config/update service, logout guard with pending check, migration/blocked handling, CSP tuning and verification.
- **DoD**: installed app launches and navigates offline; updating does not lose queued work; security checklist has no unresolved critical/high findings.

#### M9 — Production simulation, observability, and release readiness

- **Objective**: Prove the system under realistic faults, make it operable, polish quality attributes, and finalize documentation.
- **Key concepts**: structured logging/MDC, Micrometer metrics, Actuator; chaos engineering principles and safety; the six-question debugging method; performance and accessibility audits; release/rollback, migration operations, runbooks.
- **Deliverables**: chaos Compose profile + Toxiproxy + backend `chaos` profile + Playwright fault suite; complete structured logs/MDC/Micrometer/audit coverage; Sync Center diagnostics and sanitised copy-diagnostics; Lighthouse and bundle review with fixes; axe + manual keyboard/screen-reader pass; responsive polish; README, runbook, ADRs, engineering notes; demo script and final architecture walkthrough. (Stretch features are tracked separately and are not required for completion.)
- **Verification**: full E2E suite in CI; chaos scenarios (slow network, loss, server downtime, lost responses, concurrent duplicates, large queue); final load test; a11y checks; all project DoD items.
- **Core implementation work**: the chaos suite, observability completeness, and the final reliability/quality fixes.
- **DoD**: see §19. Every item in the success statement (§1.4) is demonstrable in a scripted walkthrough.

### 17.4 Concept map — frontend topics

Use this map as a reading guide: each row links a topic to the milestone where it is applied and to a concrete practice activity or common pitfall in the codebase.

| # | Topic | Milestone | How it appears in FieldSync | Practice / common pitfall |
|---|---|---|---|---|
| 1 | Browser architecture and how web apps work | M0, M1 | App shell, DOM, JS runtime, rendering vs persistence, service worker role | Draw the path from a click to an IndexedDB commit and to the server. Pitfall: treating DOM/component state as durable state. |
| 2 | Client-server communication | M1, M2 | Same-origin API, dev proxy, JSON DTOs, ProblemDetail | Inspect a push request/response and cookies in DevTools. Pitfall: designing UI around synchronous server calls. |
| 3 | HTTP lifecycle and browser networking | M2, M5 | Auth requests, `401 → refresh → retry`, idempotent sync POST, timeouts/offline | Break down one push request hop by hop. Pitfall: generic retries on non-idempotent POSTs. |
| 4 | Angular application architecture | M1 | Standalone bootstrap, providers, routing, feature folders | Add a lazy feature route and trace providers. Pitfall: NgModule-era patterns. |
| 5 | Components and component lifecycle | M1, M4 | Smart vs presentational, signal inputs/outputs, focus after render | Split `WorkItemCard` into presentational; test it. Pitfall: data fetching in constructors, state-mutating effects. |
| 6 | Dependency injection | M1, M2 | `providedIn: 'root'`, scoped facades, tokens for config/clock/IDB | Replace `CLOCK`/`IDB_FACTORY` in a test. Pitfall: `new`-ing services or service-locator patterns. |
| 7 | Angular Signals and reactive programming | M4, M5 | `SyncFacade` status, `computed` pending counts, per-record status | Replace a mutable field with a signal + computed. Pitfall: in-place mutation of arrays/objects. |
| 8 | RxJS Observables and operators | M5 | Connectivity stream, debounce, single-flight refresh, scheduling | Build the reconnect stream with `merge`/`debounceTime`; test with marbles/fake timers. Pitfall: nested subscribes/leaks. |
| 9 | State management | M4, M5 | Durable IDB vs facade vs component vs URL state; `LocalChangeBus` | Rebuild a facade from IndexedDB after clearing memory. Pitfall: making the store the source of truth. |
| 10 | Routing and navigation | M2 | Guards, route params as inputs, offline deep links, unsaved-change guard | Refresh on a record URL while offline. Pitfall: guards that require a network call or valid access token. |
| 11 | Lazy loading | M2, M9 | Lazy Sync Center/conflict routes, `@defer` for heavy UI | Inspect chunk graph and budgets. Pitfall: eager imports pulling heavy code into the initial bundle. |
| 12 | Reactive forms and validation | M2, M4, M6 | Typed forms, offline validators, resolver forms | Add a custom due-date validator; test error display. Pitfall: server-only uniqueness constraints on synced fields. |
| 13 | Browser storage: LocalStorage, SessionStorage, IndexedDB, Cache API | M4, M8 | Why IndexedDB (transactions, indexes, size); session marker only in storage; SW caches app shell only | Compare the four storages for tokens, records, outbox, app shell. Pitfall: using localStorage for records/outbox or caching API responses in SW. |
| 14 | Change detection and rendering | M1, M4, M9 | Zoneless signal-driven updates | Deliberately mutate an array to see it fail, then fix with immutable update. Pitfall: expecting Zone.js to notice. |
| 15 | Angular change detection strategies | M1, M9 | OnPush default, signal inputs, list rendering performance | Profile a large list before/after. Pitfall: mutating an input object in place. |
| 16 | HTTP interceptors and error handling | M2, M5, M8 | Auth attach, error normalisation, refresh coordination | Test N concurrent 401s with `HttpTestingController`. Pitfall: refresh loops/retry storms. |
| 17 | Authentication and authorization | M2, M8 | Guards, token storage, offline session marker, membership checks, revoked device | Simulate revoked-device and expired-refresh flows. Pitfall: treating client guards as security. |
| 18 | PWA architecture and service workers | M1, M8 | Offline app shell, update prompt, no API caching, no Background Sync | Lighthouse PWA check; close/reopen offline. Pitfall: forcing reload during sync, caching `/api`. |
| 19 | Offline application architecture | M4–M7 | Outbox, base snapshots, cursor, merge, conflicts, tombstones | Implement coalescing and rebase for in-flight edits. Pitfall: mutating a sent operation. |
| 20 | Accessibility | M4, M6, M9 | Dialogs, resolver, `aria-live`, keyboard, contrast | Complete the resolver keyboard-only; run axe. Pitfall: colour-only status indicators. |
| 21 | Responsive design | M1, M6, M9 | Mobile-first work item list/form/resolver | Build at 360 px and 1440 px with touch targets ≥ 44 px. Pitfall: desktop-only tables. |
| 22 | UI/UX fundamentals | M1, M4, M6 | Clarity of "saved locally, not synced"; loading/empty/error states; conflict UX | Design every sync state and destructive confirmation. Pitfall: generic spinners/error text. |
| 23 | Frontend performance optimization | M7, M9 | Indexed queries, pagination/virtualisation, bundle budgets, lazy routes | Profile 5,000 work items; measure before/after. Pitfall: optimising without measurement. |
| 24 | Security considerations (XSS, CSRF) | M2, M8 | CSP, HttpOnly cookies, CSRF header, sanitisation, IDB exposure | Put `<script>`-style payloads in titles and verify they render as text. Pitfall: `bypassSecurityTrustHtml` or unsafe `innerHTML`. |

### 17.5 Concept map — backend topics

Use this map alongside the frontend map: each row links a backend topic to its milestone, where it is used, and a concrete practice activity or common pitfall.

| # | Topic | Milestone | How it appears in FieldSync | Practice / common pitfall |
|---|---|---|---|---|
| 1 | JVM and Java 25 features for backend work | M0, M3 | Records for DTOs/snapshots, sealed interfaces for merge outcomes, pattern-matching switches, virtual threads considerations | Model `MergeOutcome` as a sealed interface and handle it exhaustively. Pitfall: preview features or virtual-thread pinning assumptions in production code. |
| 2 | Spring Boot application lifecycle | M1 | Starters, auto-configuration, profiles, graceful shutdown, Actuator | Run with/without DB and read the condition evaluation report. Pitfall: copying Boot 3 configuration. |
| 3 | Dependency injection and IoC | M1, M2 | Constructor injection, bean scopes, proxies | Prove self-invocation bypasses `@Transactional`. Pitfall: field injection and same-bean calls. |
| 4 | Spring MVC request lifecycle | M2, M3 | Filter chain → security → dispatcher → controller → advice | Trace a push request with a correlation-ID filter/MDC. Pitfall: business logic in controllers, relying on OSIV. |
| 5 | REST API design | M2, M3 | Resource paths, status codes, ProblemDetail, versioning, idempotent sync semantics | Design the resolve endpoint and its stale/duplicate responses. Pitfall: HTTP 200 for every failure. |
| 6 | Spring Data JPA | M2, M3 | Derived queries, `@Query`, fetch joins, projections | Eliminate an N+1 in a pull/list path, prove with SQL count. Pitfall: lazy access during mapping. |
| 7 | Hibernate persistence context | M3 | Identity map, dirty checking, flush vs commit, detached state | Log SQL and show exactly when flush/commit happens. Pitfall: assuming `save()` commits. |
| 8 | Entity lifecycle | M3 | Transient/managed/detached/removed; `persist` vs `merge` | Detach an entity, mutate it, show no UPDATE; then re-attach deliberately. Pitfall: merging arbitrary detached graphs. |
| 9 | Lazy and eager loading | M3 | Explicit fetch plans, `LazyInitializationException` with OSIV off, `@EntityGraph` | Trigger and fix a lazy-initialisation failure with a test. Pitfall: EAGER everywhere or re-enabling OSIV. |
| 10 | Transaction management | M3, M5 | Boundaries, `REQUIRES_NEW` per operation, rollback rules, proxy limitations | Test that one rejected op does not roll back successful ops. Pitfall: self-invocation/private methods, checked exceptions not rolling back by default. |
| 11 | Isolation levels | M3 | `READ COMMITTED` semantics vs what our cursor actually relies on | Demonstrate a non-repeatable read across two sessions. Pitfall: believing `REPEATABLE READ` alone fixes change-feed ordering. |
| 12 | Optimistic and pessimistic locking | M3 | `@Version`, stream-row `FOR UPDATE`, retry on optimistic failure, lock ordering | Two threads/transactions push from the same base; inspect outcomes. Pitfall: long-held locks, inconsistent lock order causing deadlocks. |
| 13 | PostgreSQL indexing | M3, M7 | Composite/partial indexes, `EXPLAIN (ANALYZE, BUFFERS)` for pull/bootstrap/list queries | Run `EXPLAIN` before/after adding a partial index. Pitfall: indexing every column and ignoring write cost. |
| 14 | Database constraints | M2, M3 | Composite FKs (project/workspace, assignee/member), CHECKs, unique keys, partial indexes | Violate the assignee-membership FK and assert the API returns the right conflict. Pitfall: relying only on application checks. |
| 15 | Flyway migrations | M1, M3, M8 | Versioned migrations, validate, expand–contract, upgrade tests | Write the next migration and test empty→latest and previous→latest. Pitfall: editing applied migrations or using `ddl-auto=update`. |
| 16 | Spring Security | M2 | Filter chain, resource server, URL/method rules, CSRF, security headers | Write 401/403/IDOR/CSRF tests for every endpoint. Pitfall: overly broad `permitAll`, disabling CSRF globally. |
| 17 | JWT authentication | M2 | Signing/validating tokens, claims (`sub`, `did`, `exp`), key handling | Assert expired tokens and revoked devices fail, and claims match the DB. Pitfall: sensitive data or long lifetimes in JWTs. |
| 18 | API validation | M2, M3 | Jakarta Validation on envelopes, server-side per-operation validation | Return a per-op `REJECTED` without failing the batch. Pitfall: trusting the client's diff or validation. |
| 19 | Exception handling | M2, M3 | ProblemDetail, error catalogue, no stack traces to clients, correlated logs | Map domain exceptions to stable error codes. Pitfall: catching everything and returning 200. |
| 20 | Integration testing | M3, M9 | `@SpringBootTest` + Testcontainers PostgreSQL, test slices, no `@Transactional` on concurrency tests | Write the concurrent-duplicate push test. Pitfall: H2 substitutes and test transactions hiding real behaviour. |
| 21 | Docker-based development | M1, M9 | Compose `db`/full stack, healthchecks, Testcontainers reuse, chaos profile | Bring the DB and full stack up with one command; run the E2E suite. Pitfall: `latest` tags and Docker init SQL duplicating Flyway. |

### 17.6 Concept guide format

Engineering notes and design write-ups for the major concepts follow this structure:

1. **Underlying mechanism** — how the browser, JVM, HTTP, or database behaves underneath the framework.
2. **Why it exists / what problem it solves** — the failure that would occur without it.
3. **Framework implementation** — how Angular or Spring implements it and where the abstraction boundaries are.
4. **Use in FieldSync** — the exact feature, invariant, and code path where it applies.
5. **Common mistakes and misconceptions** — including a small failing example where practical.
6. **Reproducible experiment** — a focused test or exercise that demonstrates the behaviour (the `spikes/` directory contains M0 examples).
7. **Diagram or mental model** — a short sequence or diagram that anchors the idea.

---

## 18. Risks and technical challenges

| # | Risk | Likelihood / impact | Mitigation | Early warning |
|---|---|---|---|---|
| R1 | Bleeding-edge baseline (Boot 4.2, Java 25, Hibernate 7.4, Jackson 3, Angular 22.3, PG 18/19) has integration surprises | Medium / Medium | M0 spikes; BOM-managed versions; official docs; fallback versions (e.g., Boot 4.1.x, PG 19/18) documented | Any spike fails or requires overridden library versions |
| R2 | Old tutorials/APIs do not match Boot 4 (starters, test packages, Jackson 3, Spring Security 7) | High / Medium | Generate from Initializr; check migration guide; verify package names against versioned docs; prefer official samples | Copy-pasted code fails to compile or silently behaves differently |
| R3 | Hibernate JSONB mapping with Jackson 3 ("missing format mapper") | Medium / Medium | Explicit M0 spike; set format mapper if needed; fallback to `JdbcClient` for revisions | Serialization errors or wrong JSON column mapping in repository tests |
| R4 | springdoc/OpenAPI incompatibility with Boot 4.2 | Medium / Low | Pin springdoc 3.3.x per compatibility table; snapshot diff; fallback: hand-maintained OpenAPI or no UI | Endpoint docs missing/mangled or startup failure |
| R5 | Angular service worker limited-feature maintenance status | Medium / Low | App shell only; isolate behind `PwaUpdateService`; verify production build; fallback custom SW/Workbox | Missing offline launch, update issues, or policy changes |
| R6 | IndexedDB complexity: auto-commit transaction trap, migrations, `blocked`/`versionchange` | High / High | Thin tested wrapper; strict transaction rules; real-browser tests; non-destructive migrations; update prompt | `TransactionInactiveError`, stuck upgrades, unexpected empty stores |
| R7 | Multi-tab and concurrent UI/sync races | Medium / High | Web Locks, BroadcastChannel, atomic record+outbox and page+cursor transactions, deterministic fake-API tests | Duplicate ops, overwritten pending edits, inconsistent badges |
| R8 | Cursor/seq correctness and per-workspace lock contention | Medium / High | Lock-allocated sequence with proof, concurrency tests, measured throughput, documented alternatives | Missed updates after cursor advance; long lock waits; throughput plateau |
| R9 | Idempotency bugs (mutated sent op, reused key with new payload, unknown outcomes) | Medium / High | Immutability invariant, coalescing only unattempted ops, request hash check, double-check after lock, lost-response tests | `IDEMPOTENCY_KEY_REUSE` in logs; duplicate versions/revisions |
| R10 | Scope creep (attachments, real-time, CRDT, encrypted local DB, more roles) | High / High | Explicit non-goals; stretch items tracked separately; finish M0–M9 first | New feature requests before M5; milestone slippage |
| R11 | Auth/session/CSRF misconfiguration | Medium / High | Same-origin topology, single-flight refresh, rotation/reuse detection, negative security tests, CSP | Refresh loops, cookies not sent, tokens in storage, 403 spikes |
| R12 | Local storage eviction or quota exhaustion | Medium / Medium | Request persistence, sync eagerly, size limits, quota UI, honest documentation | `QuotaExceededError`, unexpected missing local DB |
| R13 | Flaky or slow E2E suite | Medium / Medium | Deterministic waits, small high-value E2E suite, fake-API tests for timing scenarios, Playwright traces | Retries needed to pass CI; tests timing out |
| R14 | Per-operation transactions and stream locking limit throughput | Medium / Medium | Measure in M7; tune batch sizes; document alternatives (CDC, snapshot cursors, stream sharding) | Increasing lock wait or sync duration with queue size |
| R15 | Schedule and budget vs breadth of scope | High / Medium | Incremental milestones; split M3/M4 if needed; MVP non-goals; regular progress reviews | Two milestones behind without a documented scope adjustment |
| R16 | Local machine resource pressure from Docker/Testcontainers/browsers | Medium / Low | Lightweight images (alpine), reuse containers, limited Compose profiles, avoid observational stack by default | Slow tests/OOM on laptop |

---

## 19. Definition of Done

### 19.1 Feature-level DoD

A feature is done when:

- Its FR ID(s) are satisfied and observable in the UI/API.
- Offline, loading, empty, error, and conflict states are handled where relevant.
- The "local save = IndexedDB commit" and "server is authoritative" rules are respected.
- Tests at the right levels exist and pass in CI (pure logic, component/service, integration, and E2E if cross-system).
- API changes are reflected in OpenAPI and DTO/type checks; database changes have tested Flyway migrations.
- Accessibility basics hold (semantic HTML, labels, keyboard, focus, announcements).
- Logs/metrics/diagnostics needed to investigate failures are present (no sensitive data).
- A code review against §19.4 is complete, and relevant engineering notes or ADRs are updated.

### 19.2 Sync-affecting change DoD

Any change that touches sync must additionally satisfy:

- Invariants I1–I12 (§8.2) are reviewed explicitly and remain true.
- Failure windows are considered: before/after local transaction, before/after server commit, lost response, result apply, page apply, cursor advance, process restart.
- Idempotency, duplicate delivery, ordering, and concurrency tests are added or updated and pass.
- Pull changes proved they do not overwrite records with pending work; push results proved rebase/unblock behaves correctly.
- Authorization tests cover the new path (workspace access and device status).
- Observability (result codes, logs, metrics) lets an `operationId` be traced.

### 19.3 Milestone-level DoD

- All milestone deliverables are complete and demonstrated with a short script/demo.
- The milestone's tests pass in CI; no open P0/P1 defects.
- The milestone design and trade-offs are documented, and a walkthrough demonstrates the implemented behaviour.
- Deliberate simplifications and deferred items are recorded in the backlog/ADRs.
- The next milestone's scope and risks are reviewed.

### 19.4 Project-level DoD

**Functionality**
- All MVP FRs (MUST/SHOULD) are implemented or explicitly deferred with rationale.
- Every success statement in §1.4 is demonstrable.

**Correctness and reliability**
- E2E scenarios E2E-01…E2E-18 pass in CI (plus selected chaos scenarios).
- The failure playbook scenarios behave as specified.
- Concurrency tests for duplicate push, same-base update, cursor commit order, and crash windows pass.
- Migrations tested from empty and upgrade paths.

**Security**
- Security checklist complete; negative tests for authz/IDOR/CSRF/refresh reuse/revoked devices pass.
- No secrets in the repo; tokens not in Web Storage; CSP/security headers verified in the nginx build.
- Threat model and accepted limitations (IndexedDB exposure, offline permission staleness, no remote wipe) documented.

**Quality attributes**
- Performance baseline measured and compared with NFR targets; deviations explained.
- Accessibility: keyboard-only flows verified for core tasks and conflict resolution; automated checks show no critical issues; responsive at 360 px and desktop.
- PWA: installable, launches offline, updates without losing pending work.

**Operations and documentation**
- Structured logs, metrics, audit events, and Sync Center diagnostics are sufficient to investigate a sync failure.
- README, ADRs, OpenAPI snapshot, runbook (local dev, debugging, release/rollback), and engineering notes are current.
- CI is green and required for merges; build and E2E are reproducible with documented commands.

**Documentation and maintainability**
- The end-to-end architecture, a two-device merge/conflict flow, and the failure playbook can be demonstrated using the repository documentation and demo script.
- Engineering notes capture invariants, non-obvious design decisions, and postmortems from failure-injection runs; ADRs reflect the decisions in force.
- New contributors can run the test suites and locate the code for each concept via the repository guide (§20) and concept maps (§17.4–17.5).

### 19.5 Code review checklist (applied to every PR)

1. **Correctness**: does it meet the requirement and invariants? Are edge/failure cases handled?
2. **Boundaries**: is logic in the right layer? Any direct IDB/HTTP calls from components? Any sync code reaching into domain internals?
3. **Transactions/concurrency**: are transaction boundaries explicit and minimal? Any self-invocation, lazy loading outside a transaction, lock-order issue, or missing idempotency check?
4. **Data**: constraints/indexes/migrations consistent with code? No unbounded growth or N+1?
5. **Security**: authorization on every path, no sensitive logging, input validated server-side, no unsafe DOM/token storage?
6. **UX/a11y**: offline/pending/conflict/error states clear, keyboard/focus/labels handled?
7. **Tests**: do they prove behaviour rather than mirror implementation? Any flaky timing? Any missing regression test?
8. **Simplicity/design**: SOLID and patterns where appropriate, but no premature abstraction or overengineering? Naming consistent? Dead code removed?
9. **Observability/docs**: logs/metrics/OpenAPI/ADR/engineering note updated?

---

## 20. Repository guide and study path

This section is a reading guide for anyone who wants to understand or extend the design before working on the implementation.

### 20.1 Where things live

| Path | Contents |
|---|---|
| `README.md` | Project overview, current status, layout, quick start, documentation index |
| `docs/ARCHITECTURE.md` | This reference design and delivery plan |
| `docs/adr/` | Architecture decision records with verified versions and evidence |
| `spikes/` | M0 compatibility spikes and how to run them (see `spikes/README.md`) |
| `backend/`, `frontend/`, `e2e/`, `infra/` | Application code, tests, and infrastructure (created from M1 onward) |

### 20.2 Suggested reading order

1. **README and §1–§5** — the problem, goals, scope, and system shape.
2. **§8 (synchronization architecture)** with **§9–§10** — invariants, push/pull protocol, merge rules, cursor semantics, schema, and API. This is the core of the design.
3. **ADR-0001 and `spikes/`** — how the toolchain was verified and how to run the spikes.
4. **§6–§7 and §13** — frontend/backend structure and security model.
5. **§14–§15** — test strategy, chaos lab, and the failure playbook.
6. **§17** — delivery order and concept maps; use them as a guide when reading the code.

When the application code exists, follow data through the same order as a sync run: protocol DTOs and `SyncController` → `PushService`/`SyncOperationProcessor` → merge engine → ledger/revision/change-log repositories → Angular local database and repositories → outbox/sync engine → conflict resolver. Each step has a corresponding section above.

### 20.3 Running the M0 spikes

See `spikes/README.md` for prerequisites and commands. In short:

- `spikes/backend-spike`: `JAVA_HOME=<temurin-25> ./mvnw -B test` (Testcontainers PostgreSQL) or run the jar against `docker compose up -d db` and check `/actuator/health`.
- `spikes/indexeddb-spike`: `npm install && npx playwright test` (uses system Chrome).
- `spikes/frontend-spike`: `npm ci && npm test -- --watch=false && npm run build`, then `npx playwright test -c playwright.pwa.config.mjs`.

### 20.4 Study exercises

These exercises check understanding of the design and its failure modes; each can be done against the spikes or on paper before the corresponding milestone:

1. Trace one offline edit through the six checkpoints in §15.2, naming the store/table and state at each step.
2. Construct an interleaving where a `BIGSERIAL` change sequence lets a cursor skip a committed change; explain how the `sync_streams` lock prevents it.
3. Extend the IndexedDB spike with a write that aborts the transaction after one request, and verify that no partial data remains.
4. Add a field to `SpikeRecord` without a migration, run the tests, and observe Hibernate's schema validation failure; then add a `V2` Flyway migration and re-run.
5. Given base/local/server snapshots and a list of changed fields, compute the merge outcome and conflict fields using §8.6.
6. Start a pull with cursor `C`, delete a record after the bootstrap high-water mark `H0`, and verify that the client receives the tombstone on the incremental pull.
7. Write down the HTTP sequence for a push whose response is lost after commit, and identify where the ledger prevents a duplicate effect.

### 20.5 Questions to ask before adapting this design elsewhere

The design makes specific trade-offs (server-authoritative merge, per-workspace serialisation, REST push/pull, no binary sync). Before reusing it in another system, establish that system's real requirements:

- What must work offline, for which roles, and for how long? What is the cost of stale data, lost edits, or duplicates?
- What is the current source of truth, data model, ID strategy, delete semantics, and audit/retention requirement?
- Does an existing sync mechanism use push, pull, or both? How does it order changes and track progress (timestamps, versions, change log, CDC)?
- Who owns conflict resolution, and which fields are server-authoritative or subject to business rules?
- How are devices identified, sessions revoked, and permissions changed? Is stale offline authorization acceptable?
- How are retries, duplicates, partial failures, and crashes handled today? What is observable and what incidents have occurred?
- What are the data sensitivity, encryption, compliance, and local-device security requirements?
- What are the scale, throughput, deployment, and release-compatibility constraints?
- How is sync tested, and what release/rollback process exists?

The answers determine which parts of this design apply; different scale, platforms, offline duration, and compliance requirements can justify different choices.

---

## 21. Architecture decision register

The decisions below define the architecture baseline. They were accepted on 2026-12-22 and are applied in the order given by §17; A11 was validated by the M0 compatibility spikes in ADR-0001. Changing a decision requires a superseding ADR that updates this register and the affected sections.

| ID | Decision | Resolution | Alternatives / trade-offs | Impact if changed |
|---|---|---|---|---|
| **A1** | **Domain and MVP boundary** | FieldSync: workspaces, projects (archive only), work items (create/update/delete, assignee, status, priority, due date), OWNER/MEMBER membership. No comments, attachments, real-time, admin UI, or offline registration in v1. | A different domain (e.g., notes, inventory) is possible; it mainly changes field/relationship complexity. Adding comments/attachments expands scope significantly. | Schema, API, UI, tests, and milestone effort |
| **A2** | **Architecture style and repository layout** | Modular monolith (Spring Boot) + SPA/PWA (Angular) + single PostgreSQL; one monorepo (`frontend/`, `backend/`, `e2e/`, `infra/`, `docs/`); same-origin deployment. | Separate repos; microservices; message broker — all add operational and distributed-systems complexity that the core sync problem does not require. | Build, deployment, and CI complexity |
| **A3** | **Sync protocol shape** | REST push (batch ≤ 25, per-op transaction and result) + cursor pull (default 100, max 200) + first-class resolve endpoint; push before pull; UUID IDs; `baseVersion` per operation; protocol version in the `X-Sync-Protocol-Version` header. | Batch-level transactions (simpler but all-or-nothing; bad for partial failures); one op per request (simpler but chattier); separate push/pull services (unnecessary). | Server/client contract and failure semantics |
| **A4** | **Conflict policy** | Field-level three-way merge using revision history; manual online resolution for true field conflicts and delete/update conflicts; no client-clock LWW. | LWW/server-wins/client-wins are simpler but silently lose work; offline conflict resolution adds a second conflict protocol and is deferred. | Merge engine complexity, history storage, UX scope |
| **A5** | **Ordering and change feed** | Per-workspace `sync_streams` row locked `FOR UPDATE`; `last_change_seq` allocated in the same transaction as the change; `change_log` PK `(workspace_id, seq)`; no pruning in v1; `device_sync_state` added for operations/retention visibility. | `BIGSERIAL` (incorrect commit ordering); timestamp cursor (clock/ordering bugs); CDC/Debezium (more infrastructure); sharded streams (complex ordering). | Cursor correctness, throughput, schema |
| **A6** | **Database, history, and ORM mapping** | PostgreSQL 18.7 pinned image digest (19.0 acceptable); Flyway; typed current tables + JSONB `record_revisions` snapshots; Hibernate 7.4.18.Final managed by Boot; `ddl-auto=validate`; Hibernate JSONB mapping verified in M0, with `JdbcClient` as the documented fallback. | PostgreSQL 19.0; normalized per-entity revision tables instead of JSONB; both are viable. | Schema, repository code, migration/test setup |
| **A7** | **Auth and session approach** | Self-issued short-lived JWT access token (ES256/RS256, memory only) + rotating opaque refresh token in HttpOnly/Secure/SameSite=Lax cookie scoped to `/api/v1/auth`; CSRF double-submit for refresh/logout; Argon2id; server-issued device IDs; offline session marker (non-secret) in IndexedDB; explicit pending-change warning on logout; membership-removal purge. | Longer-lived tokens in storage (easier offline, weaker security); refresh token in body/IndexedDB (more XSS-exposed); Spring Authorization Server (overkill); session cookies (less natural for JWT requirement). | Security, interceptor/refresh design, CSRF handling, offline UX |
| **A8** | **Frontend data and state stack** | Native IndexedDB + a thin typed wrapper owned by the project (no Dexie); Signals for state, RxJS for async/event streams; no NgRx; zoneless + OnPush; typed Reactive Forms (Signal Forms evaluated separately); custom CSS with design tokens and native/CDK dialog primitives, no Angular Material. | Dexie (faster, hides transaction internals); NgRx SignalStore; Angular Material; Tailwind. All are valid but either hide IndexedDB semantics or add dependencies and style opinions beyond the requirements. | Frontend architecture, bundle size, implementation complexity |
| **A9** | **PWA and sync triggers** | Angular service worker for the app shell only (never `/api`); foreground-only sync triggers (startup, online, debounce, manual, periodic while visible, tab visible); no dependency on Background Sync API; update prompt gated by sync/form state. | Background Sync API (inconsistent support); custom service worker/Workbox (more control, more work); server push via SSE/WebSocket (deferred). | Offline launch/update behaviour and test approach |
| **A10** | **Testing and simulation tooling** | Vitest + Angular TestBed; Playwright for E2E, multi-device/multi-tab, and browser fault injection; Testcontainers PostgreSQL for backend integration; Toxiproxy + a test-only backend `chaos` profile; GitHub Actions CI running all of it. | Cypress instead of Playwright; H2 (rejected for semantics); mocks only (insufficient for IndexedDB/locking); manual testing (not repeatable). | Confidence in correctness, CI time/complexity |
| **A11** | **Version baseline** | Java 25 LTS (**Temurin 25.0.3**) · Maven Wrapper 3.10.2 · **Spring Boot 4.2.1** (Hibernate 7.4.18.Final, Spring Framework 7.1.1, Security 7.2.1, Data JPA 4.2.1, Jackson 3.1.9, Flyway 12.11.0, Testcontainers 2.0.5) · Angular CLI 22.3.2 / framework 22.3.x · Node 24.19.0 LTS · TypeScript 6.0.x · RxJS 7.8.x · **PostgreSQL 18.7** pinned image digest · Vitest 5.x · Playwright 1.66.1 · springdoc 3.3.x. Evidence: ADR-0001. | Spring Boot 4.1.x or PostgreSQL 19.0 for different support horizons; Angular 22.2.x if 22.3 shows an issue. Downgrading means re-verifying compatibility. | Build, APIs, docs, dependencies |

Minor choices that do not alter the architecture — for example Conventional Commits, a Node version-manager file, or the optional read-only inspection endpoints in §10.2 — can be adjusted during implementation without a new decision record. M0 is complete (ADR-0001); implementation continues with M1 as described in §17.
---

## 22. References

Verified on 2026-12-22:

- Spring Boot system requirements (latest 4.2.x): https://docs.spring.io/spring-boot/system-requirements.html
- Spring Boot 4.2 managed dependency coordinates: https://docs.spring.io/spring-boot/4.2/appendix/dependency-versions/coordinates.html
- Spring Boot 4.0 migration guide: https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide
- Spring Boot 4.0 release announcement: https://spring.io/blog/2025/11/20/spring-boot-4-0-0-available-now
- Hibernate ORM releases (7.x): https://hibernate.org/orm/releases
- Angular version compatibility: https://angular.dev/reference/versions
- Angular release schedule: https://angular.dev/reference/releases
- Angular service workers/PWA overview: https://angular.dev/ecosystem/service-workers
- Angular service worker getting started: https://angular.dev/ecosystem/service-workers/getting-started
- Angular testing (Vitest migration): https://angular.dev/guide/testing/migrating-to-vitest
- springdoc-openapi FAQ (Spring Boot compatibility): https://springdoc.org/faq.html
- PostgreSQL 19 release announcement: https://www.postgresql.org/about/news/postgresql-19-released-3449/
- PostgreSQL versioning policy: https://www.postgresql.org/support/versioning/
- MDN IndexedDB API: https://developer.mozilla.org/en-US/docs/Web/API/IndexedDB_API
- MDN Web Locks API: https://developer.mozilla.org/en-US/docs/Web/API/Web_Locks_API
- MDN BroadcastChannel API: https://developer.mozilla.org/en-US/docs/Web/API/BroadcastChannel
- MDN Service Worker API: https://developer.mozilla.org/en-US/docs/Web/API/Service_Worker_API
- RFC 9457 Problem Details for HTTP APIs: https://www.rfc-editor.org/rfc/rfc9457
- RFC 9110 HTTP Semantics (idempotent methods): https://www.rfc-editor.org/rfc/rfc9110

> Re-verify versions and links at the start of each milestone; the ecosystem moves quickly, especially around Spring Boot 4.x and Angular 22.x.




