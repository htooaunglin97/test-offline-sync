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
│   ├── app.ts / app.html / app.css        # application shell (header, main, footer)
│   ├── app.config.ts                      # providers: router, global error listeners
│   ├── app.routes.ts                      # lazy route definitions
│   └── features/
│       ├── home/                          # product overview page
│       └── not-found/                     # 404 state
├── styles.css                             # design tokens and global base styles
└── index.html
```

The dev server proxy is configured in `proxy.conf.json`; `/api` requests are forwarded to the backend so cookies and CSRF tokens stay first-party during development.
