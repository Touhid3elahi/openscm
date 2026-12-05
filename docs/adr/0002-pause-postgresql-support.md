# ADR-0002: Pause PostgreSQL support

- Status: Accepted
- Date: 2026-12-06
- Issue: #18

## Context

OpenSCM initially maintained schema migrations and MyBatis dialect statements for both
Oracle (`db/migration/oracle`, `databaseId="oracle"`) and PostgreSQL
(`db/migration/postgres`, `databaseId="postgres"`), with local dev and tests running on H2
in Oracle compatibility mode.

- **Oracle matches the target enterprise purchasing / EDI domain.** Core enterprise
  deployments and the default H2 `MODE=Oracle` test harness already target Oracle SQL
  semantics (sequences, types, constraints).
- **Double migrations slow development.** Writing and reviewing every Flyway migration and
  dialect-specific MyBatis statement twice adds friction for a single developer, especially
  since CI and local development run against H2 in Oracle mode rather than exercising the
  PostgreSQL migrations on every change.

## Decision

1. **Target Oracle only starting from Flyway V9.**
   - New Flyway migrations are added **only** under `backend/src/main/resources/db/migration/oracle`.
   - New MyBatis mapper statements do **not** add `databaseId="postgres"` variants.
2. **Existing PostgreSQL artifacts are kept, not deleted.**
   - `db/migration/postgres` (`V1`–`V8`), existing `databaseId="postgres"` mapper statements,
     the explicit `postgres` Spring profile, and `infra/docker-compose.yml` remain in the
     repository as a frozen baseline at V8.
3. **Default, dev, test, and CI environments run Oracle mode only.**
   - `default` / `dev` / tests use H2 in Oracle compatibility mode with `db/migration/oracle`.
   - PostgreSQL is only activated when the `postgres` profile is explicitly requested, and
     CI does not run against PostgreSQL.

## Consequences

**Positive**

- Faster feature iteration from V9 onward — one migration script and one SQL dialect to
  write, review, and test per change.
- Dev/test (H2 Oracle mode) and primary production target (Oracle) stay aligned on the
  single active migration path.
- Existing V1–V8 PostgreSQL work is preserved in git working tree rather than lost.

**Negative / risks**

- Running the backend with `--spring.profiles.active=postgres` will fall behind schema and
  mapper changes starting at V9 and will fail on features introduced after V8.
- **To resume PostgreSQL support later**, port all `V9+` migrations from
  `db/migration/oracle` to `db/migration/postgres`, add any missing `databaseId="postgres"`
  MyBatis SQL statements, and add a CI job that exercises the `postgres` profile.
