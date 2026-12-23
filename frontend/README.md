# FieldSync frontend

Angular 22 single-page application for FieldSync. See the [repository README](../README.md) for the project overview and [`docs/ARCHITECTURE.md`](../docs/ARCHITECTURE.md) for the design.

## Scripts

```bash
npm ci                # install dependencies from the lockfile
npm start             # dev server on http://localhost:4200 (proxies /api to http://localhost:8080)
npm test -- --watch=false
npm run build         # production build in dist/fieldsync-frontend/browser
```

Node version is pinned in `.nvmrc` (24.19.0).

## Structure

```text
src/
├── app/
│   ├── app.ts / app.html / app.css        # application shell (skip link, header, main, footer)
│   ├── app.config.ts                      # HTTP interceptors, router, app initializer (session restore)
│   ├── app.routes.ts                      # lazy routes and auth/workspace guards
│   ├── core/
│   │   ├── auth/                          # AuthService, models, device identity, interceptor, guards
│   │   ├── http/                          # ApiError and error-normalising interceptor
│   │   └── workspaces/                    # WorkspaceService (HTTP)
│   └── features/
│       ├── home/                          # public overview page
│       ├── auth/                          # login and registration pages
│       ├── workspaces/                    # workspace shell (switcher, create) and overview page
│       └── not-found/                     # 404 state
├── styles.css                             # design tokens, base styles, shared UI primitives
└── index.html
```

## Session and HTTP behaviour

- The access token is held in memory only; the refresh token is an HttpOnly cookie managed by the backend.
- `apiErrorInterceptor` is registered before `authInterceptor` so it converts final failures into `ApiError` while the auth interceptor still sees raw 401 responses.
- On a 401 from a protected API request, `authInterceptor` calls `AuthService.refreshAccessToken()` (single-flight) and replays the request once. Refresh/logout requests rely on Angular's automatic `X-XSRF-TOKEN` header from the `XSRF-TOKEN` cookie.
- `provideAppInitializer` calls `AuthService.restoreSession()` before the first route activates, so a reload recovers the session from the refresh cookie.
- Guards: `authGuard` (requires a session), `guestGuard` (keeps signed-in users off login/register), `workspaceGuard` (workspace must be in the accessible list), `workspaceEntryGuard` (redirects `/app` to the first workspace).

The dev server proxy is configured in `proxy.conf.json`; `/api` requests are forwarded to the backend so cookies and CSRF tokens stay first-party during development.
