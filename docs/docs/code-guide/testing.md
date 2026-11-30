# Testing

How tests are organised and what infrastructure they share. Tests live in `backend/src/test/java`,
in the same package as the code they test.

| Kind | Example | Needs Docker | Speed | Run |
| --- | --- | --- | --- | --- |
| Unit | `MoneyTest`, `QtyTest` | No | ms | `./mvnw -q test -Dtest='MoneyTest,QtyTest'` |
| Integration | `*IntegrationTest` (extend `AbstractIntegrationTest`) | Yes | ~30–60 s first, then seconds | `./mvnw test` |

---

## `AbstractIntegrationTest`
**Path:** `backend/src/test/java/np/pharmaplus/support/AbstractIntegrationTest.java`
**Added in:** Step 2

### What it does
Starts one SQL Server 2022 (Express) container per test run, runs the real
`ops/sql/00_create_database.sql` inside it, and points Spring's datasource (`pp_app`) and Flyway
(`pp_migrator`) at it via `@DynamicPropertySource`.

### Used by
Every `*IntegrationTest` class (`extends AbstractIntegrationTest` + `@SpringBootTest`).

### Rules it guarantees
- Tests run against real SQL Server: real permissions, migrations, collation, locking.
- Same logins as production; the app never runs as `sa` in tests.
- One shared container per run (static block), removed automatically afterwards.

### Before you change it
- [ ] **Docker Desktop must be running**, or every integration test fails at startup.
- [ ] **The ops script path is relative** (`../ops/sql/...`). Tests must run from `backend/`
      (Maven and IntelliJ do by default). If you move `ops/`, update the path.
- [ ] **Don't switch to H2 or another in-memory database.** It can't test `DENY`, `UPDLOCK`,
      `READ_COMMITTED_SNAPSHOT` or SQL Server-specific SQL.
- [ ] **Keep the image tag in sync** with `docker-compose.yml` (`mssql/server:2022-latest`).
- [ ] **Tests share one database.** Don't assume a table is empty; create your own data with
      unique values, or clean up what you insert.
- [ ] On M-series Macs the image runs under Rosetta. Slow first starts are normal.

### Decisions and open questions
- Testcontainers over H2 (architecture doc §10.1: "SQL Server integration tests for constraints,
  transactions, concurrency and migrations").
- Later: a Maven Failsafe split so `./mvnw test` runs only unit tests and `./mvnw verify` runs everything.

---

## `DatabaseSetupIntegrationTest`
**Path:** `backend/src/test/java/np/pharmaplus/platform/DatabaseSetupIntegrationTest.java`
**Added in:** Step 2

Automates the Step 1 manual checks. Uses the app's own `JdbcTemplate`, i.e. the `pp_app` login.

| Test | Proves |
| --- | --- |
| `healthEndpointIsUp` | app starts, `/actuator/health` returns UP |
| `flywayAppliedTheBaselineMigration` | V001 ran successfully |
| `appLoginCanInsertIntoAuditLog` | runtime login can append audit rows |
| `appLoginCannotUpdateAuditLog` | `DENY UPDATE` on `audit_log` works |
| `appLoginCannotDeleteAuditLog` | `DENY DELETE` on `audit_log` works |
| `appLoginCannotChangeTheSchema` | runtime login has no DDL rights |

**Before you change it:** the migration file name is hard-coded. Never rename applied migrations;
add new tests here when new append-only tables get `DENY`s (stock ledger, narcotics register).

---

## `ErrorHandlingIntegrationTest`
**Path:** `backend/src/test/java/np/pharmaplus/shared/error/ErrorHandlingIntegrationTest.java`
**Added in:** Step 2

Checks the real JSON clients receive. A test-only controller (`/test/errors/*`, imported only
in this test) throws each kind of exception.

| Test | Proves |
| --- | --- |
| `businessRuleViolationBecomes422WithCode` | 422, `application/problem+json`, `code`, message and `details` present |
| `notFoundBecomes404` | `BusinessException.notFound` → 404 `NOT_FOUND` |
| `invalidBodyBecomes400ListingEveryBadField` | 400 `VALIDATION_FAILED`, every bad field listed |
| `unexpectedErrorBecomes500WithoutLeakingDetails` | 500 `INTERNAL_ERROR`, no exception message or class name. **Security test.** |

**Before you change it:** if the JSON shape changes on purpose, update these tests *and* the
React error handling in the same change.