# ADR-0003: Identity, devices, and workspaces (M2)

- **Status**: Accepted — M2 completed 2026-12-23.
- **Related**: ADR-0001, ADR-0002; `docs/ARCHITECTURE.md` §6, §7, §10, §13, §17; `backend/.../auth`, `backend/.../workspace`, `frontend/src/app/core`.

## Context

M2 adds the online security foundation the rest of the product depends on:

- user accounts with password authentication;
- browser installations registered as devices, with revocation;
- short-lived access tokens plus long-lived, rotating refresh sessions;
- workspaces with `OWNER`/`MEMBER` roles and server-side authorization;
- an audit trail for security-relevant events;
- Angular login/register pages, session restoration, interceptors, guards, and a workspace shell/switcher.

The system is a same-origin SPA and a stateless Spring Security resource server. Offline sessions and local data are deliberately deferred to M4/M8; this milestone assumes connectivity and keeps credentials out of Web Storage.

## Decision

### 1. Passwords and access tokens

- Passwords are hashed with **Argon2id** (`Argon2PasswordEncoder(16, 32, 1, 16384, 2)`), with a BouncyCastle provider dependency (`bcprov-jdk18on` 1.87). Parameters are encoded in each hash.
- Login performs the same Argon2 verification even when an email is unknown (against a startup-generated dummy hash), so failure timing does not reveal whether an account exists. Unknown email and wrong password return the same `401 AUTH_INVALID_CREDENTIALS` message.
- **Access tokens** are self-issued **RS256 JWTs** with `sub` (user id), `did` (device id), `iss`, `aud`, `iat`, `exp` (15 minutes), and `jti`. They are returned in the JSON response and held only in Angular memory.
- **Signing keys**: `SigningKeyProvider` loads PEM files when `app.security.jwt.private-key-path` / `public-key-path` are configured. With neither configured it generates an ephemeral 2048-bit RSA key pair at startup and logs a warning. Ephemeral keys invalidate access tokens on restart; clients recover through the database-backed refresh cookie.
- **Token validation is stateful by design**: besides signature, issuer, audience, and expiry, `AccountStatusValidator` loads the account and device on every authenticated request. A disabled account or a revoked device makes its outstanding access tokens fail immediately, which turns access-token expiry from the revocation mechanism into only a secondary control. Cost: two primary-key lookups per request, acceptable at this stage.

### 2. Refresh sessions

- Refresh tokens are opaque 256-bit random values (base64url, 43 characters). Only their **SHA-256 hash** is stored (`refresh_tokens.token_hash varchar(64)`).
- Each session belongs to a **rotation family** (`family_id`) bound to a user and a device. Refresh rotates the token: the old row gets `used_at` and `replaced_by_id`, and a new row is added to the same family. Tokens expire after 30 days (sliding on rotation).
- `POST /api/v1/auth/refresh` locks the token row with `SELECT … FOR UPDATE` (`findByTokenHashForUpdate`) so concurrent use of the same token serializes.
- Checks run in this order: device active → account active → used/revoked (reuse) → expired. Reasons:
  - A revoked device receives `403 AUTH_DEVICE_REVOKED`, even though device revocation also revoked its refresh tokens.
  - Presenting a used or revoked token is treated as reuse: the entire family is revoked, a `REFRESH_TOKEN_REUSE_DETECTED` audit event is written, and the caller receives `401 AUTH_REFRESH_REUSED`.
  - Expired tokens are revoked and return `401 AUTH_REFRESH_EXPIRED`.
- `AuthService.refresh` is annotated `@Transactional(noRollbackFor = ApiException.class)` so reuse detection and expiry revocations commit even though the request ends with an exception. Failed logins rely on the same idea through `AuditService`'s independent transaction.
- The refresh cookie (`fieldsync_refresh`) is `HttpOnly`, `SameSite=Lax`, scoped to `Path=/api/v1/auth`, and `Secure` when `REFRESH_COOKIE_SECURE=true` (default `false` for plain-HTTP local development). The controller clears it with `Max-Age=0` on logout and on any failed refresh.
- Alongside it, `RefreshCookieService` writes **`fieldsync_session=1`**: a readable, non-secret hint cookie at `Path=/` with the same lifetime and Secure flag. The SPA uses it to skip the refresh probe when signed out and to know that CSRF must be primed before restoring a session in a new browser session. It is cleared together with the refresh cookie.
- `POST /api/v1/auth/logout` revokes the family of the presented token, audits `LOGOUT`, and clears the cookie. It is idempotent and returns `204` even without a cookie. Access tokens are stateless and remain valid until expiry unless the device is revoked.

### 3. CSRF for cookie endpoints only

- The API is a bearer-token resource server; only `POST /api/v1/auth/refresh` and `POST /api/v1/auth/logout` rely on an ambient cookie, so only those two endpoints are CSRF-protected. A request matcher ignores CSRF for every other request (including register/login and all bearer-authenticated APIs).
- CSRF uses `CookieCsrfTokenRepository.withHttpOnlyFalse()` (readable `XSRF-TOKEN` cookie, header `X-XSRF-TOKEN`) with the plain `CsrfTokenRequestAttributeHandler` (not the XOR-masking default) so the header value matches the cookie value for an SPA.
- Spring Security's deferred CSRF token is resolved by `CsrfCookieFilter` (registered after `CsrfFilter`), which also guarantees the `XSRF-TOKEN` cookie is written even if the repository did not write it. This was needed because the token is otherwise only materialized when accessed, and the mock-MVC path showed inconsistent cookie emission depending on prior requests.
- `GET /api/v1/auth/csrf` is a public endpoint that returns `204` and exists solely to bootstrap the readable `XSRF-TOKEN` cookie. `XSRF-TOKEN` is deliberately a **session** cookie (no `Max-Age`), while `fieldsync_refresh` and `fieldsync_session` persist across browser restarts. A new browser session therefore primes CSRF with this GET before calling the CSRF-protected refresh endpoint. Without it, the first startup after reopening a browser would receive `403 ACCESS_DENIED` because the refresh cookie survived but the CSRF cookie did not.
- Angular's `HttpClient` sends `X-XSRF-TOKEN` automatically for same-origin non-GET requests once the cookie exists; no manual CSRF handling is required in components.

### 4. Security error contract and route rules

- Public routes: `POST /api/v1/auth/register`, `/login`, `/refresh`, `/logout`; `GET /actuator/health`, `/actuator/info`; `/error`. Everything else requires a valid bearer token. `GET /api/v1/ping` is protected from M2 onward.
- Sessions are stateless (`SessionCreationPolicy.STATELESS`), CORS, HTTP Basic, form login, and the default logout filter are disabled.
- 401/403 responses produced by the filter chain use the same RFC 9457 shape as MVC errors: `application/problem+json` with `title`, `status`, `detail`, `instance`, `code`, `timestamp` (`ProblemAuthenticationEntryPoint`, `ProblemAccessDeniedHandler`, `ProblemResponseWriter`).
- CSRF failures are handled by the access-denied handler as `403 ACCESS_DENIED`.

### 5. Devices and browser identity

- Each browser installation stores a random UUID **install id** in `localStorage` under `fieldsync.install-id` (not a credential; it survives local data resets and is sent with register/login). The client also derives a human-readable device name/platform from the user agent.
- Devices are server-issued UUIDs. `devices` has a **partial unique index** on `(user_id, install_id) WHERE status = 'ACTIVE'` instead of a full unique constraint: revoked devices remain as history, and signing in again from the same installation registers a fresh active device instead of reactivating the revoked one.
- `POST /api/v1/devices` upserts the active device's metadata; `GET /api/v1/devices` lists the user's devices newest first; `DELETE /api/v1/devices/{deviceId}` revokes an owned device, revokes its unused refresh tokens, and audits `DEVICE_REVOKED`. Revoking an already-revoked device is a `204` no-op; unknown or foreign devices return `404 DEVICE_NOT_FOUND` (no existence leak).
- Deleting/revoking a device is idempotent and restricted to the owning user.

### 6. Workspaces, memberships, and authorization

- `workspaces` has an owner; `workspace_members` has composite PK `(workspace_id, user_id)` and role `OWNER`/`MEMBER`. Registration creates a personal workspace named `"{displayName}'s workspace"` and an `OWNER` membership in the same transaction as the account.
- `WorkspaceAccessPolicy` is the single authorization gate: `requireMember` and `requireOwner`. Non-members (and callers naming a workspace that does not exist) receive the same `403 WORKSPACE_ACCESS_DENIED`; members attempting owner-only operations receive `403 WORKSPACE_OWNER_REQUIRED`.
- Any member can list workspaces/members and read workspace details. Only the owner can add an existing active user by email or remove a member. The owner can never be removed (`409 CANNOT_REMOVE_OWNER`). Duplicate adds return `409 MEMBER_ALREADY_EXISTS`; unknown users/members return `404 USER_NOT_FOUND`/`MEMBER_NOT_FOUND`.
- Removing a member deletes only the membership row; it takes effect on the member's next request because every operation re-reads membership from the database. The "member has assigned work items" constraint from §9 is deferred to M3, when `work_items` exists (add a database foreign key plus an application check).
- Audit rows record `USER_REGISTERED`, `WORKSPACE_CREATED`, `DEVICE_REGISTERED`, `LOGIN_SUCCEEDED`, `LOGIN_FAILED`, `REFRESH_TOKEN_REUSE_DETECTED`, `LOGOUT`, `DEVICE_REVOKED`, `MEMBER_ADDED`, and `MEMBER_REMOVED`, including workspace/actor/device ids where available.

### 7. Audit persistence

- `AuditService.record` uses `Propagation.REQUIRES_NEW`, so audit rows commit even when the calling business transaction rolls back (failed logins) or ends in an `ApiException` that must persist other state changes.
- `audit_events` intentionally has no foreign keys, so security events remain recordable independently of domain rows. Metadata contains only identifiers and stable reason codes, never secrets or record content.

### 8. Angular session and navigation

- `AuthService` owns session state with signals: `user`, `workspaces`, `isAuthenticated`; the access token is a private in-memory field exposed only through `getAccessToken()`.
- `refreshAccessToken()` is single-flight (`refreshInFlight` promise shared by concurrent callers). A 401/403 from refresh clears the local session; network failures do not clear it.
- `restoreSession()` runs in `provideAppInitializer`. If the readable `fieldsync_session` hint cookie is absent, it clears state and returns without any HTTP request (no noisy 401/403 on a first visit). Otherwise it calls `GET /auth/csrf` to mint a fresh `XSRF-TOKEN` cookie, then refresh → `GET /users/me` → `GET /workspaces`; any failure clears the session and leaves the app signed out.
- `login`/`register` send the install id + device metadata; `register` creates the account and logs in immediately. `logout` always clears local state, even if the server call fails.
- HTTP interceptors run in the order `apiErrorInterceptor` (outermost) → `authInterceptor`. The auth interceptor attaches the bearer token to `/api/**` except auth endpoints; on a 401 from a protected API it refreshes once through the shared `refreshAccessToken()` and replays the request with a `HttpContextToken` retry marker. The error interceptor converts failed responses into `ApiError` (`status`, `code`, `message`, `fieldErrors`; network failures become `NETWORK_ERROR`).
- Guards: `authGuard` (redirect `/login?returnUrl=…`), `guestGuard` (signed-in users leave login/register for `/app`), `workspaceGuard` (workspace must be in the user's list), `workspaceEntryGuard` (`/app` resolves to the first workspace's overview or `/`).
- Routes: `/`, `/login`, `/register`, `/app` (guard-only redirect), `/w/:workspaceId` → `WorkspaceShell` (workspace switcher, create-workspace form, account/sign-out) with child `overview` → `WorkspaceOverviewPage` (details, members list, owner-only add/remove with inline confirmation). Route params are bound with `withComponentInputBinding()` and `paramsInheritanceStrategy: 'always'`.
- Register and login use typed Reactive Forms with accessible validation messages, server-error alerts, and pending states. Shared design primitives (buttons, fields, alerts, cards, badges) live in `styles.css`.
- `DeviceIdentityService` derives the install id (localStorage with in-memory fallback) and device description; storage failures do not break sign-in.

## Verification

| Check | Result |
|---|---|
| Backend `./mvnw -B verify` | **25 tests passed** — `FieldSyncApplicationTests` (7), `ApiExceptionHandlingIntegrationTest` (3), `AuthFlowIntegrationTest` (11), `WorkspaceAccessIntegrationTest` (4) |
| Frontend `CI=true npm test -- --watch=false` | **37 tests passed** across 11 spec files (auth service, interceptor, guards, login/register pages, workspace service/page, routes, shell, home, 404) |
| Frontend production build | Initial **288.20 kB raw / 78.93 kB transfer** (within 300 kB warning / 500 kB error budget); lazy route chunks for auth pages, workspace shell/overview, home, 404 |
| Live dev-stack smoke via Angular proxy | register `201` → workspace list `200` → refresh with refresh cookie + `X-XSRF-TOKEN` `200` and rotated token → workspace create `201` → workspace list includes new workspace → `/login` serves the SPA |
| Headless Chrome (system Chrome) | fresh signed-out visit to `/` makes **zero** failed HTTP requests / console errors; UI registration reaches the workspace overview with no errors; a persistent browser profile closed and reopened restores the session (hint + `/auth/csrf` + refresh) and opens the workspace with no errors |
| Static analysis of test flow | Refresh without CSRF returns `403 ACCESS_DENIED`; replaying a rotated refresh token returns `401 AUTH_REFRESH_REUSED` and revokes the family; a revoked device's access token returns `401 AUTH_INVALID_TOKEN` and its refresh returns `403 AUTH_DEVICE_REVOKED` |

## Consequences

- **New dependency**: BouncyCastle (`bcprov-jdk18on` 1.87) for Argon2id; version pinned explicitly in the backend POM because Boot 4.2.1 does not manage it.
- **Schema notes vs. the design draft**: `refresh_tokens.token_hash` is `varchar(64)` (not `char(64)`) to keep Hibernate validation simple; devices use the partial unique active-device index described above. `docs/ARCHITECTURE.md` §9 is updated to match.
- **Operational note**: with no PEM keys configured, restarting the backend invalidates access tokens but not refresh sessions; tests and local development rely on this. Production-like environments should configure key files.
- **Known trade-off**: access-token validation performs two database lookups per request to make revocation immediate. Caching or embedding a device epoch can replace this if throughput demands it later.
- **Deferred**: member removal when the user has assigned work items (M3, with `work_items`); offline session marker and local data (M4/M8); rate limiting on login/refresh; password reset/MFA; refresh-token cleanup job.
- **Frontend bundle**: the initial bundle is close to the 300 kB warning threshold (288 kB raw) after adding the router guards, Reactive Forms, and HTTP client. Future growth should lazy-load heavier features and may require revisiting the budget explicitly.

- **Startup refresh probe (fixed before commit)**: the first implementation called `POST /auth/refresh` unconditionally on startup. With no CSRF cookie this produced `403 ACCESS_DENIED` on every first visit and, worse, would have failed session restore in a new browser session because `XSRF-TOKEN` is a session cookie while the refresh cookie persists. The `fieldsync_session` hint cookie plus `GET /auth/csrf` bootstrap resolve both cases.
