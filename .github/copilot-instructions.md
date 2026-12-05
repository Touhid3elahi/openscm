# OpenSCM — agent guide

Procure-to-Pay + supply-chain EDI platform. Portfolio project, public repo.

## Stack
- backend/: Java 21, Spring Boot 3.5, Spring Modulith 1.4 (modular monolith), MyBatis (SQL in resources/mapper/**/*.xml), Flyway (latest migration: V9)
- DB: Oracle is primary. Dev/test uses H2 in Oracle mode. Postgres support is paused (see ADR-002). Add new migrations ONLY under `db/migration/oracle`. Do not add `databaseId="postgres"` SQL for new features.
- frontend/: Next.js 16 (App Router, server components), TypeScript, Tailwind, shadcn/radix. Bilingual ja/en via src/lib/i18n.ts. Read frontend/AGENTS.md before frontend work.
- edi-engine/: not started yet (X12 850/856/810). EDI spec PDFs are in repo root — read only the pages you need.
- No Docker on the dev PC. Don't add steps that need it to run tests.

## Modules (backend/src/main/java/com/openscm)
masterdata, purchasing, receiving, invoice, shipping, notification, audit, identity, events.
- Respect ADR-001 (docs/adr/0001-modular-monolith.md): modules talk via public API or domain events only; no reaching into another module's internals.
- Spring Modulith forbids module cycles. Cross-module event records that would create one live in `events` (e.g. `GoodsReceiptPosted`: receiving publishes, purchasing + audit listen, while receiving reads POs via purchasing's public `PurchaseOrderQuery`). `events` holds only immutable event records.
- Cross-module side effects (audit, notification) = domain events + @ApplicationModuleListener.
- Current user: identity.CurrentUserProvider.

## Demo users
Keycloak authentication (#5) isn't wired in yet. In the `dev` profile (default), `DevHeaderCurrentUserProvider` reads the acting user from the `X-Demo-User` header (allowed: `buyer1`, `buyer2`, `approver1`; anything else falls back to `system`). The frontend's sidebar demo user switcher stores the choice in a cookie and sends it on every backend call. Other profiles use `DefaultCurrentUserProvider`, which always returns `system`.

## Purchase order status flow
`DRAFT` → `SUBMITTED` → `APPROVED` | `REJECTED`; `REJECTED` → `DRAFT` (reopen). Approve/reject require the acting user to differ from the order's creator (403 otherwise) and only apply from `SUBMITTED` (409 otherwise); every transition uses optimistic locking via `version`.
Goods receipts (`POST /api/receiving/receipts`) are accepted only for `APPROVED` or `PARTIALLY_RECEIVED` orders (409 otherwise); cumulative received qty per line may not exceed the ordered qty (422 with line info). After each receipt purchasing's `GoodsReceiptPosted` listener moves the order `APPROVED`/`PARTIALLY_RECEIVED` → `PARTIALLY_RECEIVED`, or → `RECEIVED` once every line is fully received (asynchronous, after commit, no client `version`; it never moves a `RECEIVED` order backwards).

## Commands
- Backend test: `cd backend && mvn -B verify`
- Frontend: `cd frontend && npm run typecheck && npm test && npm run build`
- Run all of these before every commit; all must be green (same as CI).

## Rules
- Branch per issue: `feature/<issue#>-<slug>` or `fix/<issue#>-<slug>` from `main`. Never commit to main directly.
- Commit style: conventional commits, e.g. `feat(purchasing): ... (Closes #15)` / `(Refs #15)`.
- Open a PR to main when done; PR body lists what changed and how it was tested.
- Never edit an applied Flyway migration; add the next V number.
- Optimistic locking with `version` on updates; invalid state → 409 domain exception.
- Every new UI label needs both ja and en in i18n.ts.
- Do not commit frontend/next-env.d.ts changes or target/, node_modules/.
- Keep changes scoped to the issue. Don't refactor unrelated code.
