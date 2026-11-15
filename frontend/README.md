# frontend

Next.js App Router + TypeScript + Tailwind CSS + shadcn/ui buyer/supplier portal skeleton. Issue #4.

## Run
Use Node.js 22.6+ (an LTS release is recommended). Start the backend first (http://localhost:8081), then:
```bash
cd frontend
npm ci
npm run dev
```
Open http://localhost:3000 → supplier list (data comes from the Spring Boot API).

- Login screen (UI only): http://localhost:3000/login. Credential inputs are disabled; **Enter demo** opens the supplier list without authentication. No credentials are collected or submitted. Real Keycloak login and access control belong to issue #5; do not expose this demo publicly.
- Backend URL: `BACKEND_URL` (default `http://localhost:8081`, see `.env.example`)
- For a different backend, copy `.env.example` to `.env.local`, edit `BACKEND_URL`, and restart Next.js. Set it before production builds as well, because API rewrites are generated at build time.
- UI language: Japanese by default; the Japanese/EN switch persists the choice in a cookie.
- Supplier failures display a localized error and log the cause on the Next.js server; an empty result displays an empty-state message.

## Validation
```bash
npm test
npm run typecheck
npm run build
```

The focused API tests use Node's built-in test runner and experimental TypeScript stripping. For a production preview, run `npm run start` after building (stop `npm run dev` first).

Check `/login` in both languages, enter the demo, confirm the three seeded suppliers, then reload to verify the selected language persists. The header links back to the demo login screen; it does not claim to end an authenticated session.
