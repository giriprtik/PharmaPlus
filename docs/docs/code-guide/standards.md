# Engineering standards

Every file follows these rules. Code review checks against this page.
Changing a standard is an ADR-level decision. Update this page in the same commit.

---

## 1. Database (SQL Server + Flyway)

### Naming
| Thing | Convention | Example |
| --- | --- | --- |
| Table | singular, snake_case | `branch`, `stock_ledger` |
| Column | snake_case | `pan_vat_no`, `created_at` |
| Primary key | `pk_<table>` | `pk_branch` |
| Foreign key | `fk_<table>_<referenced>` | `fk_branch_company` |
| Unique | `uq_<table>_<cols>` | `uq_branch_company_code` |
| Check | `ck_<table>_<rule>` | `ck_branch_code` |
| Default | `df_<table>_<col>` | `df_branch_is_active` |
| Index | `ix_<table>_<cols>` | `ix_audit_log_entity` |

Every constraint is **named**. Auto-generated names (`PK__branch__3213E83F...`) differ per
database and make later migrations impossible to write.

### Types
| Data | Type |
| --- | --- |
| Surrogate id | `BIGINT IDENTITY(1,1)` |
| Codes, PAN, phone, email (ASCII by nature) | `VARCHAR(n)` |
| Names, addresses, free text (may be Nepali) | `NVARCHAR(n)` |
| Money | `DECIMAL(19,4)` (`Money.COLUMN_*`) |
| Quantity | `DECIMAL(19,4)` (`Qty.COLUMN_*`) |
| Instant (when something happened) | `DATETIME2(3)`, UTC |
| Business date (expiry, invoice date) | `DATE` |
| Flag | `BIT NOT NULL` with a named default |
| Enum | `VARCHAR(30)` + `CHECK (col IN (...))`, mirrored by a Java enum (known deviation: `bs_calendar_year.status` is `NVARCHAR(20)`, fixed forward in Step 7, File 6) |
| Never | `FLOAT`/`REAL` for money or qty, `MONEY`, `TEXT`/`NTEXT`, `DATETIME` |

### Every mutable table has the `BaseEntity` columns
`id, version, created_at, created_by, updated_at, updated_by`. Append-only tables
(ledgers, audit, registers) have `id` + their own timestamp only, and get `DENY UPDATE, DELETE`.

### Rules
- **No `ON DELETE CASCADE`.** Ever. Deleting a branch must never silently delete stock history.
- **No hard deletes of master data** (company, branch, location, product, party). Set `is_active = 0`.
  The runtime role gets `DENY DELETE` on these tables.
- **Index every foreign key column.** SQL Server does not do it automatically. (A unique constraint
  that *starts* with the FK column counts.)
- **Business rules the database can enforce, it enforces:** `NOT NULL`, `UNIQUE`, `CHECK`, FKs.
  Java checks too (for friendly messages); the database is the backstop.
- **Migrations are immutable** once applied anywhere. Fix forward with a new `V00n`.
- **One migration per step/feature**, named `V<nnn>__<what>.sql`.
- **Inside `LIKE '[...]'`, a `-` is a range character.** To allow hyphens, strip them first
  (`REPLACE(col, N'-', N'') ... NOT LIKE N'%[^a-z0-9.]%'`). Regression: `ck_app_setting_key` (V008).
  (Known deviation: V008 uses `Latin1_General_BIN`, not `Latin1_General_100_BIN2`; equivalent for ASCII keys, aligned in Step 7, File 6.)
- **Format checks use a binary collation** (`COLLATE Latin1_General_100_BIN2`), because character
  ranges like `[A-Z]` under a case-insensitive collation also match lowercase and accented letters.
- **IDENTITY ids have gaps** (failed inserts, rollbacks, restarts all consume values). Never show
  `id` to users or use it as a document number. Gap-free numbers come from `doc_series` (Step 5).
- **No ad-hoc data fixes in production SQL.** Raw `UPDATE`s skip `version` (optimistic locking) and the
  audit columns. Data fixes go through the app, or through a reviewed script that sets
  `version = version + 1`, `updated_at = SYSUTCDATETIME()`, `updated_by = '<ticket/your name>'`.
  - Native/JDBC writes must set `updated_at`/`updated_by` explicitly (JPA auditing doesn't see them).
- Usernames are never renamed or reused: `*_by` columns store the username.
- **Times:** instants are stored UTC (`SYSUTCDATETIME()`, `DATETIME2(3)`); JDBC code binds and reads them as UTC
  `LocalDateTime`, never through the JVM's time zone. **Business dates are Nepal dates** (`BsCalendar.NEPAL`).
- Never commit build output: `backend/target/`, `frontend/dist/`, `node_modules/` are in `.gitignore`.
  If one shows up in `git status`, run `git rm -r --cached <path>`; don't commit it.
  - **CHECK constraints and NULL:** a CHECK only rejects FALSE; NULL makes a comparison UNKNOWN, which passes.
  Every optional column in a CHECK needs an explicit `IS NOT NULL` where it must be set.
  Regression: `ck_product_ingredient_strength` (V015) accepted a strength without a unit.

## 2. API
- Base path **`/api/v1/...`**, plural nouns: `/api/v1/companies/{id}/branches`.
- **Never expose entities.** Request and response bodies are DTO `record`s (prevents mass assignment).
- Required booleans/numbers in requests are `Boolean`/`Integer` + `@NotNull`, never primitives.
- Parent ids come from the path, never from the body. Immutable fields are absent from update requests.
- Create returns **201** + `Location` header; update returns **200**; validation 400; rule 422; conflict 409.
- Errors are RFC 7807 problem JSON with a stable `code` (`GlobalExceptionHandler`).
- Updates carry the `version` the client last saw; services call `entity.assertVersion(request.version())`
  **before** changing anything (409 on mismatch).
- Writes use `saveAndFlush` so responses contain the real version and timestamps.- Lists are paginated (`page`, `size`, max 100) once a table can grow beyond a few hundred rows.
- Posting endpoints (invoice, GRN, sale) require an `Idempotency-Key` header (Step 8).

## 3. Security
- **Secrets never in git.** Passwords come from environment variables or git-ignored local files.
- **Least privilege:** app login = data only; migrator login = DDL; neither is `sa`.
- **Parameterized SQL only.** Never build SQL by string concatenation with input.
- **Validate all input** at the API edge (`@Valid`) and re-check rules in services.
- **Authorization on the server** for every endpoint (Step 4); the UI hiding a button is not security.
- **Never log** passwords, tokens, full patient details, or full request bodies with personal data.
- **Errors never leak internals** (stack traces, SQL, class names) to clients.
- Dependencies: no `-SNAPSHOT` / unpinned versions; review CVE alerts before release.
- **Local services listen on 127.0.0.1 only** (Docker ports `127.0.0.1:1433:1433`, `server.address: 127.0.0.1`
  in the local profile), never on all interfaces, especially while authentication is missing.
  - Passwords: bcrypt cost ≥ 12 via `DelegatingPasswordEncoder`; only hashes are stored; never logged.
- Login failures never reveal whether the username exists (same message, same timing).
- Anything stored in the session must be `Serializable`, small, and free of secrets.
- Deny by default; every public path is listed in `SecurityConfig` and has a test.
- Browser auth = server-side session cookie (HttpOnly, Secure, SameSite=Strict) + CSRF header on writes. SPA and API share one origin; no CORS.
- Passwords: min length (setting), max 72 bytes UTF-8, not containing the username; no complexity rules or expiry.
- Any credential change ends the user's other sessions and rotates the current session ID.
- Every endpoint has an explicit rule in its module's `HttpAuthorizationRules`; each module ends with `denyAll()` for its prefix.
- Code checks permissions + scopes (`ScopeAccess`), never role names. Children are always loaded through their parent.
- Actuator: only `health` is exposed; details need `system.health.details`; probes are public and status-only.
- **Audit every change that matters** through `shared.audit.AuditLog`, after the rule checks and the save. Use
  `recordIndependently` only for denials that must survive the rollback. Never put secrets, typed passwords or unknown
  typed usernames into audit rows (the guard rejects secret-looking keys).
- **Business-tunable values are settings** (`shared.settings.SettingKey`), not `application.yml`. Every setting has a
  range that acts as a security floor. Operations values (URLs, secrets, ports) stay in env/yml (ADR-013, ADR-018).
- Behind nginx, forwarded headers are trusted only from private-network proxies; nginx overwrites `X-Forwarded-For`.

## 4. Code
- Package per module: `np.pharmaplus.<module>` with `api` (public contract: DTOs, enums, limits, service
  interfaces, events) and `internal` (entities, repositories, service implementation).
  `internal` may import `api`; **`api` never imports `internal`**; other modules use only `api`.
- **Constructor injection only.** No `@Autowired` on fields.
- `- `@Transactional` on **service** methods only, never on controllers or repositories.
  Class default `@Transactional(readOnly = true)`; write methods override with `@Transactional`.
- Service write order: load (scoped) → `assertVersion` → check rules → change → `saveAndFlush` → map to DTO.
- Duplicate checks run **after** normalisation (construct the entity first, then `exists...`).
- Money is `Money`, quantity is `Qty`, time comes from the injected `Clock`.
- Entities have no public setters for invariants; changes go through intention-revealing methods
  (`branch.deactivate()`, not `setActive(false)` from a controller).
- Codes are normalised (trimmed, upper-case) in the service before saving.
- No compiler warnings, including deprecations.
- Entity `String` fields mapped to `NVARCHAR` columns carry `@Nationalized`.
- Enums are stored with `@Enumerated(EnumType.STRING)`, never `ORDINAL` (reordering would corrupt data).
- `toUpperCase` / `toLowerCase` on data always take `Locale.ROOT`.
- - No `@OneToMany` / `@ManyToMany` collections unless the parent truly owns and loads its children together
  (e.g. `Role.permissions`). Collections are `Set`s (not `List`s), always `LAZY`, with the justification in a comment.
- `@ManyToOne` always declares `fetch = FetchType.LAZY` (the JPA default is EAGER → N+1 queries).
- Lazy relationships are only touched inside a transaction; services map entities to DTOs before returning.
- Entities don't override `toString()` with relationship fields (lazy loading from a log line).
- User-triggerable rule violations throw `BusinessException` (422); impossible-state guards throw
  `IllegalArgumentException` / `IllegalStateException` (500 = bug).
- Repositories extend `org.springframework.data.repository.Repository` and declare only the methods
  used. Master-data repositories have no delete methods.
- Repositories are package-private inside `<module>.internal`; other code goes through the service.
  (Known deviation: `AppSettingRepository` and `BsCalendarYearRepository` extend `JpaRepository`, and `AppSetting` /
  `BsCalendarYear` lack `@Nationalized` on their `NVARCHAR` fields. Fixed forward in Step 7, File 6.)
- Cross-module contracts that several modules need and that would otherwise create a dependency cycle live in
  `shared.*` (`shared.settings`, `shared.audit`, `shared.calendar`); the implementation stays in its module.
- Lookups of child records always include the parent id (IDOR protection).

## 5. Definition of done (every file)
- [ ] Compiles with no warnings
- [ ] Tests added or updated; `./mvnw test` green
- [ ] Code-guide section added or updated in the same commit (the file's own section, the module's index row in
      `README.md`, `testing.md` for new tests, `follow-ups.md` for anything deferred)
- [ ] Follows this page (or this page is updated, with a reason)
- [ ] Committed; pushed at the end of the step
- [ ] Every business rule has a test named after the rule and its result (`deactivatingX_withY_is422`)
- [ ] Every bug found gets a regression test, marked `// Regression` with the reason
- Merged through a PR with `backend` and `frontend` checks green.
---

## Known production gaps (tracked, not forgotten)
**Do not deploy anywhere reachable by others until every 🔴 is closed.**

| # | Gap | Risk | Closed in |
| --- | --- | --- | --- |
| G1 | ✅ ~~No authentication/authorization~~ | — | Closed in Step 4 |
| G2 | ✅ ~~Actuator endpoints unauthenticated~~ | — | Closed in Step 4, File 12 |
| G3 | 🟠 `trustServerCertificate=true` in the default DB URL | DB traffic open to man-in-the-middle on untrusted networks | Before first deployment: real certificate, `trustServerCertificate=false` via `PP_DB_URL` |
| G4 | ✅ ~~Business audit trail not wired~~ | — | Closed in Step 7, File 4 (retention still open: F22) |
| G5 | 🟠 No correlation ID in logs or error responses (audit rows have one since Step 7) | Hard to trace a user's error report to logs | F6 |
| G6 | 🟡 No rate limiting on login and sensitive endpoints | Brute force | Release gate (follow-ups.md) |
| G7 | 🟡 Backups not automated | Data loss | Ops runbook before go-live |