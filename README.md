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
---

## Roadmap
Each step is a small vertical slice: code + tests + a code-guide section, committed and pushed.

| Step | Builds | You'll learn | Status |
| --- | --- | --- | --- |
| 1 | Skeleton, SQL Server in Docker, Flyway V001 `audit_log`, two DB logins | Boot, config, migrations, least privilege | ✅ Done |
| 2 | Shared kernel: `Money`, `Qty`, converters, `BaseEntity`, `Clock`, auditing, error handling + first tests | Value objects, records, JPA auditing, RFC 7807, Testcontainers | ✅ Done |
| 3 | Organization: company, branch, location (first full vertical slice) + schema guard test | Entity, repository, service, controller, DTO, validation | |
| 4 | Identity: users, roles, permissions, scopes, login (JWT) | Spring Security, `@PreAuthorize` | |
| 5 | Platform: audit + correlation ID + BS calendar & fiscal year + numbering (`doc_series`) | AOP, filters, AD↔BS lookup table, `UPDLOCK` | |
| 6 | Product + pack units + generic | Aggregates, unit conversion | |
| 7 | Batch + stock ledger + balance + FEFO allocator (+ `UnitCost` decision) | Core engine: transactions, locking, concurrency tests | |
| 8 | Goods receipt (GRN) posting | Posting template, idempotency, outbox | |
| 9+ | Distribution, POS, hospital profile, returns, accounting, tax reports | Reusing the engine | |

Detailed design for every step: [docs/architecture/PharmaPlus_Architecture.md](docs/architecture/PharmaPlus_Architecture.md) (§10.3 build order).
What each file does: [docs/code-guide/README.md](docs/code-guide/README.md).