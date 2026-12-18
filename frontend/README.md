# Students frontend

Angular 22 app with one page, Add Student, styled with Bootstrap 5.

## Prerequisites

- Node 24.15 or newer
- The backend running (see `../backend/README.md`) to save a student for real

## Commands

```bash
npm install     # install dependencies
npm start       # dev server at http://localhost:4200
npm test        # unit tests (Vitest)
npm run lint    # ESLint, including template accessibility rules
npm run build   # production build into dist/
npx prettier --check .   # formatting check (use --write to fix)
```

## Backend URL

The base URL of the backend comes from `src/environments/`:

- `environment.development.ts` is used by `npm start` and points to `http://localhost:8080`.
- `environment.ts` is used by the production build. Its empty `apiBaseUrl` means "same origin", so the web server that serves the app must route `/api` to the backend.

Everything in `src/environments/` ships to the browser, so never put a secret there. Only `src/app/core/api/` calls the backend.
