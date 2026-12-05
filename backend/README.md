# backend

Spring Boot 3 modular monolith (Java 21, MyBatis, Flyway). Issue #3.

## Run (no Docker needed)
Open `backend/` in IntelliJ as a Maven project, then run `OpenScmApplication`.
Or from a terminal with Maven installed:
```bash
cd backend
mvn spring-boot:run
```
The default `dev` profile uses in-memory **H2 in Oracle mode**.

- Health: http://localhost:8081/actuator/health
- Suppliers API: http://localhost:8081/api/masterdata/suppliers
- H2 console: http://localhost:8081/h2-console (JDBC URL `jdbc:h2:mem:openscm;MODE=Oracle;DB_CLOSE_DELAY=-1;DEFAULT_NULL_ORDERING=HIGH`, user `sa`, empty password)

The default port is `8081`; override it with `SERVER_PORT`. Set the frontend's `BACKEND_URL` to the same address.

## Test
```bash
mvn test
```
`ModularityTests` (Spring Modulith) fails if one module uses another module's internals.

## Database profiles
| Profile | DB | Migrations |
|---|---|---|
| `dev` (default) | H2, Oracle mode | `db/migration/oracle` |
| `oracle` | Oracle Database | `db/migration/oracle` |
| `postgres` (paused at V8 — [ADR-002](../docs/adr/0002-pause-postgresql-support.md)) | PostgreSQL | `db/migration/postgres` |

Run with another profile: `mvn spring-boot:run -Dspring-boot.run.profiles=oracle` and set `DB_URL`, `DB_USERNAME`, `DB_PASSWORD`.

## Modules (`com.openscm.*`)
identity · masterdata · purchasing · shipping · receiving · invoice · notification · audit
