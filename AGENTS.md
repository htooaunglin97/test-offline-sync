# FieldSync contributor and agent guide

## Project snapshot

- FieldSync is an offline-first work item tracker. The Angular 22 SPA lives in `frontend/`, the Spring Boot 4.2.1 / Java 25 API in `backend/`, and PostgreSQL 18.7 runs from `infra/compose/compose.yaml`.
- The design and delivery plan is `docs/ARCHITECTURE.md`. Read the relevant section before changing behaviour: §8 for synchronization, §9–§10 for schema/API, §13 for auth, §17 for milestones, §19 for the review checklist, §20 for the reading guide. Decisions are recorded in `docs/adr/`.
- Current state: M0 (compatibility spikes), M1 (foundations and CI), and M2 (identity, devices, workspaces) are implemented. Synchronization (M3–M7) is designed but not implemented yet. Do not add code for a later milestone unless the user explicitly asks.
- Docs, code, comments, and commit messages are in English and written as normal project documentation.

## Commands

Safe for agents to run when useful:

- `make test`
- `make test-backend`
- `make test-frontend`
- `cd backend && ./mvnw -B verify`
- `cd backend && ./mvnw -B test`
- `cd frontend && CI=true npm test -- --watch=false`
- `cd frontend && npm run build`
- read-only git: `git status`, `git diff`, `git log`, `git show`, `git branch`, `git rev-parse`

Ask before running:

- `make dev`, `make db-up`, `make db-down`, any dev server, watcher, or long-running process
- dependency installs (`npm install`, `npm ci`) or Maven dependency downloads
- anything that changes git state (the agent must never run git writes at all; see below)

JDK 25 is required for the backend; `scripts/java-env.sh` resolves it. Angular CLI analytics is disabled.

## Conventions

- **Backend**: package by module (`com.fieldsync.<module>.api`, `application`, `domain`, `infrastructure`); constructor injection; DTOs as records; entities never leave the service layer; `@Transactional` at service boundaries; errors use `ErrorCode`, `ApiException`, and RFC 9457 problem responses; no `open-in-view`; Flyway owns the schema (`ddl-auto=validate`).
- **Database**: additive Flyway migrations; constraints and indexes live in migrations; test with Testcontainers PostgreSQL 18.7, not H2 or an in-memory substitute.
- **Frontend**: Angular standalone components, zoneless change detection, signals for state, RxJS for async streams and events, typed Reactive Forms, lazy feature routes, shared design primitives in `frontend/src/styles.css`. Do not add a UI framework without an explicit decision.
- **Tests**: keep tests at the lowest useful layer; cover failure paths; for sync-affecting changes reference invariants I1–I12 (`docs/ARCHITECTURE.md` §8.2) and the relevant failure windows.
- **Docs**: update `README.md`, `docs/ARCHITECTURE.md`, and ADRs when behaviour or decisions change. Keep status sections accurate (implemented vs designed-only).

## Working agreement

- **Coach first**: by default, explain the objective, concepts, and design constraints, then propose a small plan and wait. Do not edit files unless the user explicitly asks for implementation in `pair` mode.
- **Pair steps**: in `pair` mode, state the exact files and changes, wait for approval, make one small change, run the relevant check, and stop for review. Never refactor unrelated code.
- **User owns git**: use only read-only git commands. Never stage, commit, push, pull, reset, rebase, switch branches, or rewrite history. When a commit is due, summarise the change and provide a suggested commit message plus the exact command for the user to run.
- **Processes**: do not start the dev stack or leave background processes running unless asked.
- **Handoff**: after each step state what changed, how to verify it, what the user should review, and the next small step.
- **Personal notes**: keep personal study notes in `.notes/` (git-ignored). Do not add tutoring or "learning" meta-commentary to product docs, code, or comments.
