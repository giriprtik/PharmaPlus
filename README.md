# PharmaPlus

Pharmaceutical distribution, retail and hospital pharmacy platform.
Java 21 · Spring Boot 4.1 · SQL Server · React + TypeScript (later).

Architecture: [`docs/architecture/PharmaPlus_Architecture.md`](docs/architecture/PharmaPlus_Architecture.md)

```
pharmaplus/
├─ backend/                      Spring Boot API (modular monolith)
│  ├─ pom.xml
│  └─ src/main/
│     ├─ java/np/pharmaplus/     one package per module, added step by step
│     └─ resources/
│        ├─ application.yml
│        └─ db/migration/        Flyway SQL migrations (V001, V002 ...)
├─ ops/sql/                      one-time DBA scripts (database, logins, roles)
├─ docs/architecture/            diagrams and decisions
└─ docker-compose.yml            local SQL Server
```

---

## Step 1: an empty app that boots, connects and migrates

**Goal:** `GET /actuator/health` returns `UP`, the database check is green, and
Flyway has created `audit_log`, which the app login cannot edit.

### Prerequisites
- JDK 21 (`java -version`). Temurin or Microsoft Build of OpenJDK both work.
- Maven 3.9+ (`mvn -v`), or IntelliJ IDEA, which bundles it.
- Docker Desktop. On an M1/M2 Mac, turn on *"Use Rosetta for x86/amd64 emulation"*.

### Run it
```bash
# 1. Start SQL Server
docker compose up -d
docker compose ps                      # wait until pp-sql shows "healthy"

# 2. Create the database, logins and roles (once)
docker exec -it pp-sql /opt/mssql-tools18/bin/sqlcmd -S localhost -U sa \
  -P 'ChangeMe_Sa#2026' -C -i /ops/00_create_database.sql \
  -v MIGRATOR_PASSWORD='ChangeMe_Migrator#2026' APP_PASSWORD='ChangeMe_App#2026'

# 3. Local settings with your passwords (git-ignored)
cp backend/src/main/resources/application-local.example.yml \
   backend/src/main/resources/application-local.yml

# 4. Run the API
cd backend
mvn wrapper:wrapper                    # once: creates ./mvnw so everyone uses the same Maven
SPRING_PROFILES_ACTIVE=local ./mvnw spring-boot:run
```
Windows PowerShell: `$env:SPRING_PROFILES_ACTIVE="local"; .\mvnw spring-boot:run`

### Check it worked
1. The startup log shows `Successfully applied 1 migration to schema [dbo], now at version v001`.
2. `curl localhost:8080/actuator/health` returns `"status":"UP"`, with `"db":{"status":"UP"}`.
3. Flyway's history table shows one row:
   ```bash
   docker exec -it pp-sql /opt/mssql-tools18/bin/sqlcmd -S localhost -U sa -P 'ChangeMe_Sa#2026' -C \
     -d PharmaPlus -Q "SELECT version, description, success FROM flyway_schema_history"
   ```

### Exercise: prove the audit log is append-only
Log in **as the app user** and try to tamper with history:
```bash
docker exec -it pp-sql /opt/mssql-tools18/bin/sqlcmd -S localhost -U pp_app -P 'ChangeMe_App#2026' -C -d PharmaPlus
1> INSERT INTO audit_log(action, reason) VALUES ('TEST', 'hello');
2> GO          -- works
1> UPDATE audit_log SET reason = 'changed';
2> GO          -- expect: "The UPDATE permission was denied on the object 'audit_log'"
1> DELETE FROM audit_log;
2> GO          -- expect: "The DELETE permission was denied ..."
```
The database enforces the rule, so a bug in Java code can't break it.

### What you learned (.NET to Spring)
| Here | .NET equivalent | Note |
| --- | --- | --- |
| `pom.xml` | `.csproj` + NuGet | `<parent>` pins all versions, like central package management |
| `@SpringBootApplication` | `Program.cs` + `builder.Services` | DI registrations are found by package scanning |
| `application.yml` + profiles | `appsettings.json` + `appsettings.{Env}.json` | `${ENV:default}` reads environment variables |
| Flyway `V001__*.sql` | EF Core migrations | SQL-first; the files are immutable once applied |
| `ddl-auto: validate` | (no EF equivalent) | Hibernate checks entities against the schema and never alters it |
| Actuator | `AddHealthChecks()` | Free DB health check |
| Two logins | separate connection strings | Migrator = DDL, app = data only (Rev 2 §6.2) |
| READ_COMMITTED_SNAPSHOT | same SQL Server setting | Stops reports from blocking the POS |

### Commit
```bash
git init && git add . && git commit -m "Step 1: Spring Boot skeleton, SQL Server, Flyway V001 audit_log"
```

---
## Running tests
Docker Desktop must be running for integration tests.
```bash
cd backend
./mvnw test                                   # everything (unit + integration)
./mvnw test -Dtest='MoneyTest,QtyTest'        # unit tests only, no Docker, seconds
./mvnw test -Dtest=ErrorHandlingIntegrationTest   # one class
```
What each test covers: [docs/code-guide/testing.md](docs/code-guide/testing.md).

## Running the frontend
Backend on 8080 first, then: `cd frontend && npm install && npm run dev` → open http://localhost:5173.

---
## Running the full stack (like a customer server)
See [docs/docs/code-guide/deployment.md](docs/docs/code-guide/deployment.md): `deploy/` + Docker Compose → http://localhost:8088.

## First start of a new installation
1. Set `PP_BOOTSTRAP_ADMIN_USERNAME` (a personal admin name, e.g. `ramesh.admin`) and `PP_BOOTSTRAP_ADMIN_PASSWORD`
   (≥ 10 characters, must not contain the username).
2. Start the app. Look for `Created first administrator '...'` in the log.
3. Log in with those credentials; you'll be asked to change the password immediately.
4. **Remove both variables** from the environment / secret store.

## Roadmap
Each step is a small vertical slice: code + tests + a code-guide section, committed and pushed.
Product decisions: [ADR-012](docs/adr/ADR-012-deployment-and-customer-isolation.md) (one installation per customer,
cloud-first), [ADR-013](docs/adr/ADR-013-configurable-product.md) (rules in code, values in settings).

| Step | Builds | You'll learn | Status |
| --- | --- | --- | --- |
| 1 | Skeleton, SQL Server in Docker, Flyway, two DB logins | Boot, config, migrations, least privilege | ✅ Done |
| 2 | Shared kernel: `Money`, `Qty`, `BaseEntity`, `Clock`, auditing, error handling, Testcontainers | Value objects, JPA auditing, RFC 7807 | ✅ Done |
| 3 | Organization: company, branch, location + schema guard | Full vertical slice | ✅ Done |
| 4 | Identity & security: users, roles, scoped grants, session login (idle 10 min / max 24 h), lockout, password policy + forced change, problem JSON for 401/403, permission + scope rules on every endpoint, actuator lockdown, first-admin bootstrap | Spring Security, sessions, CSRF, URL rules with scopes | ✅ Done |
| 5 | **React foundation:** Vite + React + TypeScript, API client (CSRF, problem JSON), login, forced change-password, idle-timeout handling, app shell with menu by permission, company/branch/location screens | SPA auth with cookies, typed API client, data fetching | 🚧 In progress |
| 6 | User administration (API + screens): users, roles, grants, admin reset, deactivate, unlock, end sessions on change, scope-filtered lists (F34, F56, F58, F60); **POS groundwork: `CASHIER` role, `sales.override`, supervisor override endpoint (ADR-016)** | Admin workflows, session revocation, step-up auth | 🚧 next |
| 7 | Platform: **settings module** (admin-configurable), audit trail + archiving plan, correlation ID, BS calendar & fiscal year, `doc_series` numbering | Typed settings, AOP, AD↔BS, `UPDLOCK` | |
| 8 | Product master: generics, products, units of measure, pack units, barcodes, custom fields | Aggregates, unit conversion | |
| 9 | Inventory engine: batch, stock ledger, FEFO, near-expiry, transfers, counts, `UnitCost` | Transactions, locking, concurrency | |
| 10 | Purchase: PO, GRN posting, supplier returns | Posting template, idempotency, outbox | |
| 11 | **POS (online):** registers/terminals, keyboard-first sale screen, payments, printing, suspend/recall, overrides, shifts/till, IRD-compliant billing | Keyboard UX, step-up approval, idempotency | |
| 12 | **POS (offline):** local catalogue + outbox, capacity limits, number blocks, sync and conflict review | IndexedDB, sync protocols | |
| 13+ | Wholesale (credit policy, challan-first), hospital (integration API + API-client auth F21, ward modes, narcotics), full accounting, IRD/CBMS, import tools, project explorer page | Reusing the engine | |
- **Step 8 — Product catalogue ✅ Done.** Shared catalogue for all companies: units, 3-level categories,
  manufacturers, generics, products (8 kinds) with composition, packs and barcodes, custom fields;
  barcode lookup for the POS; catalogue setup and product screens. ADR-020.
- **Step 9 — Stock engine 🚧 Next.** Batches, append-only stock ledger, balances, FEFO, receive/issue/transfer/adjust,
  opening stock, stock screens.

Detailed design for every step: [docs/architecture/PharmaPlus_Architecture.md](docs/architecture/PharmaPlus_Architecture.md) (§10.3 build order).
What each file does: [docs/code-guide/README.md](docs/code-guide/README.md).

Roadmap / Step 8 plan: change File 6, custom fields, from V016 to V017.

docker exec -it pp-sql bash -c '/opt/mssql-tools18/bin/sqlcmd -S localhost -U sa -P "$MSSQL_SA_PASSWORD" -C \
  -Q "ALTER LOGIN pp_migrator WITH PASSWORD = '"'"'ChangeMe_Migrator#2026'"'"'"'
./mvnw spring-boot:run -Dspring-boot.run.profiles=local

> If `backend/src/main/resources/application-local.yml` is missing (fresh clone, or after the commit that stopped
> tracking it): `cp application-local.example.yml application-local.yml`. It is git-ignored and holds dev-only passwords.


run cmds:
open -a Docker
until docker info >/dev/null 2>&1; do sleep 2; done; echo "Docker up"
./mvnw clean test

docker start pp-sql
cd ~/Documents/PharmaPlus/backend && ./mvnw spring-boot:run -Dspring-boot.run.profiles=local

cd ~/Documents/PharmaPlus/frontend && npm run api:types && npm run dev