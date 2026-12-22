# M0 compatibility spikes

These projects are **throwaway verification spikes** built during milestone M0. They are not the application implementation. Their purpose is to prove the risky parts of the technology baseline before feature work starts. Results and exact versions are recorded in [`docs/adr/0001-tech-baseline.md`](../docs/adr/0001-tech-baseline.md).

## Prerequisites

- **JDK 25** (the project targets Eclipse Temurin 25.0.3). On the reference machine the default `JAVA_HOME` pointed to Java 21, so set it explicitly for Maven commands.
- **Docker** with Compose (for the Compose database and Testcontainers).
- **Node.js 24.19+** and npm 11 (Angular 22 requires `^24.15.0` on the Node 24 line).
- **Google Chrome** installed (Playwright uses `channel: 'chrome'`, no browser download is required).

The first Maven build and `npm install` can take several minutes on a slow connection. Testcontainers pulls `testcontainers/ryuk:0.14.0` once on first run.

## 1. `backend-spike`

Spring Boot 4.2.1, Java 25, PostgreSQL 18.7, Flyway, Hibernate ORM 7.4.18, Jackson 3.1.9, Testcontainers.

**What it proves**

- Spring Initializr / Boot 4.2.1 modular starters compile with `--release 25` (class-file major version 69).
- Flyway migrates a PostgreSQL 18.7 database and Hibernate `ddl-auto=validate` accepts the entity mappings against it.
- JSONB columns map to `Map<String, Object>` through `@JdbcTypeCode(SqlTypes.JSON)` without extra format-mapper configuration; PostgreSQL JSON operators and Hibernate round-trips both work.
- `@Version` increments on update; `@ServiceConnection` wires a Testcontainers `postgres:18-bookworm` container pinned by digest.
- A packaged jar runs against the Compose database and reports `/actuator/health` `UP`.

**Run the tests (Testcontainers)**

```bash
cd spikes/backend-spike
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-25.jdk/Contents/Home ./mvnw -B test
```

Expected: `Tests run: 3, Failures: 0, Errors: 0, Skipped: 0` (`JsonbRevisionSpikeTest`, `SpikeApplicationTests`, `Java25LanguageSpikeTest`).

**Run against the Compose database**

```bash
cd spikes/backend-spike
docker compose up -d db
# wait until healthy: docker compose ps
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-25.jdk/Contents/Home ./mvnw -B -DskipTests package
JAVA_HOME=/Library/Java/JavaVirtualMachines/temurin-25.jdk/Contents/Home \
  java -jar target/spike-0.0.1-SNAPSHOT.jar --server.port=18080
# in another terminal:
curl http://localhost:18080/actuator/health
docker compose down          # stops the database, keeps the named volume
```

The database is exposed on host port **5433** (container port 5432). The image is pinned to `postgres:18-bookworm@sha256:e742a2668255221388004f3a42b6150a2103f5054ab3a4a93ae9e4f01e551c35` (PostgreSQL 18.7). PostgreSQL 18 images keep data under `/var/lib/postgresql/18/docker`; the Compose volume is mounted at `/var/lib/postgresql` accordingly.

**Main files**

- `src/main/resources/db/migration/V1__spike_schema.sql` — Flyway migration.
- `src/main/java/com/fieldsync/spike/SpikeRecord.java` — typed JPA entity with `@Version`.
- `src/main/java/com/fieldsync/spike/SpikeRevision.java` — entity with a JSONB `Map<String, Object>` column.
- `src/test/java/com/fieldsync/spike/JsonbRevisionSpikeTest.java` — JSONB, Flyway, JPA validate, and versioning assertions.
- `src/test/java/com/fieldsync/spike/Java25LanguageSpikeTest.java` — sealed interface, records, and pattern switch.

## 2. `indexeddb-spike`

A plain HTML/JS page driven by Playwright to verify IndexedDB transaction behaviour in a real browser.

**What it proves**

- A `readwrite` transaction commits and the value survives a page reload.
- Starting a transaction, awaiting a non-IndexedDB task (`setTimeout`), and then issuing `store.put()` throws `TransactionInactiveError` and writes nothing — the transaction auto-commits when control returns to the event loop. The application's local database wrapper must prevent this pattern.
- Multiple requests in one transaction commit together.

**Run**

```bash
cd spikes/indexeddb-spike
npm install
npx playwright test
```

Expected: `3 passed`. The test serves the page with Python's `http.server` on `http://127.0.0.1:4310` and launches system Chrome headlessly.

**Main files**

- `spike.js` — `window.spike` helpers (`atomicWrite`, `chainedWrite`, `writeAfterNonIdbAwait`, `read`, `clearAll`).
- `tests/transaction.spec.js` — the three assertions above.

## 3. `frontend-spike`

An Angular 22.3 workspace generated with the CLI defaults (standalone, zoneless, strict TypeScript, Vitest) plus `@angular/pwa`.

**What it proves**

- A production build (`ng build`, production configuration by default) succeeds with the current CLI/toolchain.
- The generated `ngsw-config.json` precaches the app shell and has no `dataGroups` for `/api`.
- The service worker registers and activates; after going offline, a full page reload still renders the application shell from Cache Storage.
- Vitest runs the generated component spec.

**Run**

```bash
cd spikes/frontend-spike
npm ci
CI=true npm test -- --watch=false     # Vitest: 2 tests passed
npm run build                         # output: dist/frontend-spike/browser
npx playwright test -c playwright.pwa.config.mjs   # 1 test passed
```

At the time of the spike, the production build's initial bundle was 134.14 kB raw / 39.60 kB estimated transfer. The offline test serves `dist/frontend-spike/browser` with Python's `http.server` on `http://127.0.0.1:4300`.

**Main files**

- `ngsw-config.json` — generated app-shell precache configuration.
- `src/app/app.config.ts` — `provideServiceWorker('ngsw-worker.js', { enabled: !isDevMode(), registrationStrategy: 'registerWhenStable:30000' })`.
- `e2e/pwa-offline.spec.mjs` — offline launch test.
- `playwright.pwa.config.mjs` — Playwright configuration for the production build.

## Notes and observations

- **Spring Initializr version id**: the metadata's internal id `4.2.1.RELEASE` produces an unresolvable POM; `bootVersion=4.2.1` produces the correct Maven parent. Always check generated build files.
- **Boot 4 modular starters**: `spring-boot-starter-webmvc`, `spring-boot-starter-flyway`, `spring-boot-starter-webmvc-test`, `spring-boot-starter-data-jpa-test`, `spring-boot-starter-flyway-test`, `spring-boot-starter-actuator-test`, `spring-boot-testcontainers`.
- **Testcontainers 2.x**: artifacts `testcontainers-postgresql`, `testcontainers-junit-jupiter`; class `org.testcontainers.postgresql.PostgreSQLContainer`.
- **npm allow-scripts warnings**: npm 11 listed optional native packages (`esbuild`, `lmdb`, `@parcel/watcher`, `msgpackr-extract`) as not covered by `allowScripts`. They did not affect Vitest, the production build, or Playwright in this environment.
- **Keep or remove**: these spikes are safe to delete once the application has equivalent tests; ADR-0001 retains the recorded evidence.
