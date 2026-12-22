# ADR-0001: Technology baseline (M0 compatibility spikes)

- **Status**: Accepted — M0 completed 2026-12-22; all four compatibility spikes passed (evidence below).
- **Decision owner**: Architecture (design decision A11 in `docs/ARCHITECTURE.md`).
- **Related**: `docs/ARCHITECTURE.md` §0, §21; `spikes/README.md`.

## Context

FieldSync needs a stable, mutually compatible baseline across Java 25, Spring Boot 4.x, Hibernate ORM, Angular 22, PostgreSQL, Docker, and the browser. Version compatibility was verified against official sources during planning, but the risky combinations were only proven on paper. M0 turns each risk into a runnable spike with recorded evidence so later milestones build on verified behaviour rather than assumptions.

Two versions moved between planning (2026-12-22) and spike creation:

- Spring Initializr now offers **Spring Boot 4.2.1** as the current 4.2.x patch (the planning baseline said 4.2.0). The spike uses 4.2.1.
- npm resolves newer Angular 22.3.x patches than the planning date's 22.3.3; the spike uses the current CLI 22.3.2 and whatever patch versions it locks.

## Decision

Use the following **exact** baseline, pinned in the repository (Maven Wrapper, Boot parent/BOM, npm lockfile, Docker image digest). Do not use `:latest`.

### Backend and platform

| Item | Pinned version | Evidence / note |
|---|---|---|
| JDK | Eclipse Temurin **25.0.3** (LTS, `25.0.3+9` cask build) | `java -version`; compiled with `javac [release 25]` |
| Maven | **3.10.2** via Maven Wrapper (wrapper 3.3.4) | `./mvnw -v` |
| Spring Boot | **4.2.1** | Spring Initializr / `spring-boot-starter-parent` |
| Spring Framework | **7.1.1** | `spring-framework.version` from the Boot BOM |
| Spring Security | **7.2.1** | `spring-security.version` from the Boot BOM (used from M2) |
| Spring Data BOM | **2026.1.1** | `spring-data-bom.version` from the Boot BOM |
| Hibernate ORM | **7.4.18.Final** | Managed by Boot 4.2.1; startup log `HHH000001` |
| Flyway | **12.11.0** | Managed by Boot; `flyway-database-postgresql` |
| PostgreSQL JDBC | **42.7.15** | Managed by Boot |
| Jackson | **3.1.9** (`tools.jackson.*`) | Managed by Boot; used by Hibernate JSON mapping |
| Testcontainers | **2.0.5** | `testcontainers-postgresql`, `testcontainers-junit-jupiter`, Ryuk 0.14.0 pulled at first run |
| JUnit Platform | **6.1.3** | Transitive from Boot 4.2.1 test starters |
| Local runtime | Docker **29.8.2**, Docker Compose **v5.5.0**, OrbStack on arm64 | `docker info`; Docker is reachable from Testcontainers |

### Database

| Item | Pinned value | Evidence / note |
|---|---|---|
| PostgreSQL engine | **18.7** (`PostgreSQL 18.7 (Debian 18.7-1.pgdg12+5)`) | `select version()` against Compose DB and Testcontainers |
| Image | `postgres:18-bookworm@sha256:e742a2668255221388004f3a42b6150a2103f5054ab3a4a93ae9e4f01e551c35` | Locally verified image; digest equals the image's `RepoDigests` entry |
| PG18 volume path | `/var/lib/postgresql` (PGDATA is `/var/lib/postgresql/18/docker`) | Verified `SHOW data_directory`; mounting the old `/var/lib/postgresql/data` path is wrong for PG18 |
| Testcontainers image | Same image and digest as Compose, with `.asCompatibleSubstituteFor("postgres")` | Test passed |

> Note: Docker Hub lists `postgres:18.7-alpine3.25` as well, but the pull from this network was too slow and timed out. The Debian bookworm image was already present and runs PostgreSQL 18.7; it is pinned by digest. Switching to an alpine variant later is a new digest change and needs the same verification.

### Frontend, tooling, and test browsers

| Item | Pinned version | Evidence / note |
|---|---|---|
| Node.js | **24.19.0** (LTS line required by Angular 22: `^24.15.0`) | `node -v` |
| npm | **11.17.0** | `npm -v` |
| Angular CLI / build | **22.3.2** (`@angular/cli`, `@angular/build`) | Workspace generated with `ng new`; lockfile committed |
| Angular framework packages | **22.3.4** (`@angular/core`, `common`, `compiler`, `compiler-cli`, `forms`, `platform-browser`, `router`, `service-worker`) | Resolved by the lockfile from the `^22.3.0` ranges; `ng new --zoneless --style=css --ssr=false` defaults |
| PWA schematic | `@angular/pwa` **22.3.2** (used via `ng add`, not a runtime dependency) | Added `ngsw-config.json`, manifest, icons, `provideServiceWorker`, and the `serviceWorker` build option |
| TypeScript | **6.0.3** (`~6.0.2` in `package.json`) | Angular 22 requires `>=6.0 <6.1` |
| RxJS | **7.8.2** (`~7.8.0` in `package.json`) | Satisfies Angular 22's `^6.5.3 || ^7.4.0` requirement |
| Unit test tooling | **Vitest 5.1.2**, jsdom **31.3.0**, Vite **8.4.5** (`@angular/build:unit-test`) | Angular CLI default in 22 |
| E2E / browser automation | **@playwright/test 1.66.1**, system Google Chrome **159.0.8154.113** (`channel: 'chrome'`) | Used for the IndexedDB and PWA spikes; no Playwright browser download needed |
| Package manager | npm **11.17.0** with committed `package-lock.json` | `packageManager: npm@11.17.0` in `package.json` |

## Spike results

### Spike 1 — Boot 4.2.1 + Java 25 + PostgreSQL 18.7 + Flyway + JPA validate + Testcontainers (backend-spike)

**Result: PASS**

- Generated from Spring Initializr. Note: the metadata's internal version id is `4.2.1.RELEASE`, but the generated POM with that literal version is unresolvable; passing `bootVersion=4.2.1` produces the correct Maven parent `4.2.1`. Always check generated build files against the repository.
- Boot 4.2.1 uses modular starters: `spring-boot-starter-webmvc`, `spring-boot-starter-flyway`, plus test modules such as `spring-boot-starter-webmvc-test`, `spring-boot-starter-data-jpa-test`, `spring-boot-starter-flyway-test`, and `spring-boot-starter-actuator-test`.
- Testcontainers 2.x coordinates and packages: `org.testcontainers:testcontainers-postgresql`, `org.testcontainers:testcontainers-junit-jupiter`, class `org.testcontainers.postgresql.PostgreSQLContainer`, Ryuk `0.14.0`. `@ServiceConnection` wires the container to the datasource.
- Flyway 12.11.0 ran `V1__spike_schema.sql` on PostgreSQL 18.7 inside Testcontainers; Hibernate started with `spring.jpa.hibernate.ddl-auto=validate` and `spring.jpa.open-in-view=false` and validated both entities against the migrated schema.
- Hibernate `@Version` incremented from 0 to 1 on update.
- Command: `JAVA_HOME=<temurin-25> ./mvnw -B test` → `Tests run: 3, Failures: 0, Errors: 0, Skipped: 0`, `BUILD SUCCESS`.
- Compose flow: `docker compose up -d db` → PostgreSQL 18.7 healthy on host port 5433, data directory `/var/lib/postgresql/18/docker`. Running the packaged jar against the Compose database migrated the schema, started Tomcat, and returned `UP` from `/actuator/health` with the `db` component healthy.
- Artifact: fat jar built at `target/spike-0.0.1-SNAPSHOT.jar`; Java 25 class-file major version **69** verified with `javap -verbose`.

### Spike 2 — JSONB revision snapshots with Hibernate 7.4.18 + Jackson 3.1.9 (inside backend-spike)

**Result: PASS, with no extra format-mapper property required**

- `SpikeRevision.data` is `Map<String, Object>` annotated with `@JdbcTypeCode(SqlTypes.JSON)` and `@Column(columnDefinition = "jsonb")`.
- Hibernate 7.4.18 auto-selected its Jackson 3 format mapper in Boot 4.2.1; no `hibernate.type.json_format_mapper` setting was needed. (Keep the property and `JdbcClient` fallback documented in case a future patch changes auto-detection.)
- Verified in PostgreSQL: `information_schema.columns.data_type = 'jsonb'`; JSON operators `->>`, `->`, nested access `data->'nested'->>'pressureBar' = '4.2'`; and round-trip back into Java `Map`/`List` through Hibernate.
- Fallback (not needed): `JdbcClient` with explicit JSON serialization if auto-detection or mapping breaks.

### Spike 3 — IndexedDB transaction semantics in a real browser (indexeddb-spike)

**Result: PASS (3/3 Playwright tests in Google Chrome 159)**

- `atomicWrite` commits and the value is readable after a full page reload.
- Starting a `readwrite` transaction, awaiting `setTimeout(25ms)`, then calling `store.put()` throws **`TransactionInactiveError`** and writes nothing. This is the auto-commit trap the local database wrapper must prevent.
- Multiple `put()` requests issued in one transaction commit together.
- Command: `npx playwright test` → `3 passed`.

### Spike 4 — Angular 22 production build + service worker offline launch (frontend-spike)

**Result: PASS**

- Workspace generated with Angular CLI 22.3.2: standalone bootstrap, no `zone.js`/zone provider (zoneless), strict TypeScript, CSS, no SSR/routing, Vitest test builder, production build as the default configuration. The generated root component is standalone and signal-based.
- PWA support added with `ng add @angular/pwa@22.3.2`: `ngsw-config.json`, manifest, icon set, `provideServiceWorker('ngsw-worker.js', { enabled: !isDevMode(), registrationStrategy: 'registerWhenStable:30000' })`, and the `serviceWorker` production build option. The generated `ngsw-config.json` precaches the app shell (`index.html`, `manifest.webmanifest`, CSS, JS, favicon) and lazily caches image/font assets; it has **no `dataGroups` for `/api`**.
- Unit tests: `CI=true npm test -- --watch=false` → Vitest 5.1.2, **2 test files / 2 tests passed** (generated `App` spec).
- Production build: `npm run build` succeeded. Bare-shell initial bundle: **134.14 kB raw / 39.60 kB estimated transfer** (`main-WTU6GUMV.js`), one CSS file. Build output at `dist/frontend-spike/browser/` includes `ngsw-worker.js`, `ngsw.json`, and `safety-worker.js`.
- Generated service worker manifest (`ngsw.json`): 13 hash-table entries; app-shell asset group 5 URLs; lazy assets group 8 URLs.
- Offline check: Playwright (`channel: 'chrome'`, Google Chrome 159) against the production build served over `http://127.0.0.1:4300`.
  - The worker registered and activated; the test confirmed app-shell files are present in the Cache Storage and that no `/api/` entries are cached.
  - After `context.setOffline(true)` and a full page reload, the app shell still rendered (`Hello, frontend-spike`).
  - Command: `npx playwright test -c playwright.pwa.config.mjs` → **1 passed**.
- Note: npm 11 reported `allow-scripts` warnings for optional native tooling (esbuild, lmdb, parcel/watcher, msgpackr-extract). They did not affect install, Vitest, the production build, or Playwright in this spike; CI should still use `npm ci` with the lockfile and watch this npm behaviour.

## Consequences

- **Baseline vs. the planning draft**: Spring Boot **4.2.1** (not 4.2.0), with Hibernate **7.4.18.Final**, Spring Framework **7.1.1**, Spring Security **7.2.1**, Jackson **3.1.9**, PostgreSQL JDBC **42.7.15**, Spring Data BOM **2026.1.1**. `docs/ARCHITECTURE.md` §0 and §21/A11 reflect these values.
- **PostgreSQL image is pinned by digest** in Compose and Testcontainers (Spike 1) so both paths use identical 18.7 bits. Docker init SQL is not used; Flyway owns the schema.
- **Hibernate JSONB mapping is proven** for revision history; no JDBC fallback is needed at this time. `JsonbRevisionSpikeTest` records the expected behaviour; the application will keep equivalent repository-level coverage.
- **IndexedDB wrapper must enforce** "no non-IDB awaits inside a transaction"; the spike tests are the reference for the rule.
- **Angular PWA strategy validated**: the built-in service worker caches the app shell and launches offline from a production build. Its config must stay free of `/api` data groups; data synchronisation remains the sync engine's responsibility. The PWA test runs the production build served statically, with Playwright using the system Chrome channel (no browser download).
- **Resolved frontend versions**: Angular framework **22.3.4**, CLI/build **22.3.2**, TypeScript **6.0.3**, RxJS **7.8.2**, Vitest **5.1.2**, jsdom **31.3.0**, Playwright **1.66.1**. Package ranges remain `^22.3.0`/`~6.0.2`/`~7.8.0`; the committed `package-lock.json` is the exact pin.
- **Network notes**: direct downloads were slow in this environment (Maven Central, npm, Docker Hub pull of the alpine image). Prefer the locally verified PG image digest, cache Maven/npm dependencies, avoid unnecessary dependencies, and allow longer timeouts for first builds.
- **Spike code is throwaway** under `spikes/` and is not the product implementation. It documents how each risk was verified and can be removed once the application has equivalent coverage; the ADR and its evidence remain.
- **Next step**: M1 (foundations and CI) starts from this baseline; see `docs/ARCHITECTURE.md` §17.
