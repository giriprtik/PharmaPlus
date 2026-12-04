# Shared kernel

Small types every module uses. Package: `np.pharmaplus.shared`.
Nothing here may depend on a business module (inventory, pos, ...). Dependencies point inward only.

---

## `Money`
**Path:** `backend/src/main/java/np/pharmaplus/shared/domain/Money.java`
**Added in:** Step 2

### What it does
An immutable amount in Nepalese Rupees, rounded HALF_UP to 2 decimal places in exactly
one place: the constructor.

### Used by
Every price, discount, tax, invoice total, payment and ledger amount, from Step 6 onward.
Stored via `MoneyConverter` in columns of type `DECIMAL(19,4)`.

### Rules it guarantees
- Scale is always 2. `Money.of("10.5")` equals `Money.of("10.50")`.
- Rounding is HALF_UP, applied once per operation (2.345 → 2.35).
- Never null inside; `Money.of(null)` throws.
- Immutable: every operation returns a new instance, so sharing `Money.ZERO` is safe.
- `percent()` is exact before rounding (`movePointLeft(2)` = ÷100 with no precision loss).

### Before you change it
- [ ] **Changing `SCALE` or `ROUNDING`** changes every future calculation. Posted invoices
      must never be recalculated, so old and new documents would round differently.
      Agree with the accountant first (questionnaire F-1), then add a test for the new rule.
- [ ] **Calculation scale ≠ storage scale.** `SCALE` (2) is the rounding rule. Columns are always
      `DECIMAL(COLUMN_PRECISION, COLUMN_SCALE)` = `DECIMAL(19,4)`, the same 9 bytes as (18,2),
      so `SCALE` can grow to 3 or 4 with **no migration**. Only going beyond 4 needs `ALTER COLUMN`s.
- [ ] **Entities never hard-code numbers:** `@Column(precision = Money.COLUMN_PRECISION, scale = Money.COLUMN_SCALE)`.
- [ ] **Never use SQL Server's `MONEY` type.** It loses precision in division.
- [ ] The schema guard test (Step 3) fails if any money column isn't `DECIMAL(19,4)`.
- [ ] **Never add a `double` constructor or `of(double)`.** `0.1` as a double is
      0.1000000000000000055…; money from doubles drifts. Accept `String`, `long`, `BigDecimal` only.
- [ ] **Don't add setters or mutable fields.** `Money.ZERO` is shared everywhere.
- [ ] **Using `divide`?** Always pass a scale and rounding mode:
      `a.divide(b, SCALE, ROUNDING)`. Without them, 1 ÷ 3 throws `ArithmeticException`.
- [ ] **Multi-currency is out of scope.** Adding a currency field touches every table and report.
      That needs a decision record (ADR), not a quick edit.
- [ ] **`toString()` is for logs only.** Invoice and screen formatting (Nepali digit
      grouping like 1,00,000, "Rs." prefix) belongs in the UI and print layer.

### Tests
`MoneyTest` (unit, no database): `./mvnw -q test -Dtest=MoneyTest`

| Test | Proves |
| --- | --- |
| `equalAmountsWithDifferentScaleAreEqual` | 10.5 == 10.50 for Money (but not for raw BigDecimal) |
| `roundsHalfUpToTwoDecimals` | 2.345 → 2.35, scale always 2. **Fails if `ROUNDING` changes.** |
| `rateTimesFactor` | rate × factor rounds once at the end |
| `percentage` | 13% VAT-style calculation, including rounding up |
| `whyPercentUsesMovePointLeftNotDivide` | `divide()` without a scale throws; `movePointLeft` is exact |
| `sumAndArithmetic` | sum, minus, negative and zero checks |
| `readableToString` | log format `NPR 1500.00` |

**Testing tip:** compare `BigDecimal` values with `isEqualByComparingTo`, never `isEqualTo`.

### Decisions and open questions
- NPR only, single currency. *(Architecture doc §1, drivers)*
- HALF_UP rounding is an assumption until the accountant confirms (questionnaire F-1).
- Rounding is per line, then totals are summed. Confirm that IRD invoice rules accept this.
- Money columns are `DECIMAL(19,4)`, while Money rounds to 2 dp. That's headroom at zero storage cost
  (SQL Server: 9 bytes for precision 10–19). Rejected: `MONEY` type, BIGINT paisa, alias types.
- **Money is for amounts on documents (2 dp).** Per-base-unit costs (e.g. Rs 345.67 per box of 100 →
  3.4567 per tablet) lose precision at 2 dp and make stock valuation drift.
  Open decision for Step 7: store batch cost per pack unit as invoiced, and/or add a
  `UnitCost` type at `DECIMAL(19,6)` for valuation. Don't widen Money's scale.

---

## `Qty`
**Path:** `backend/src/main/java/np/pharmaplus/shared/domain/Qty.java`
**Added in:** Step 2

### What it does
An immutable stock quantity in the product's **base unit** (tablet, ml, piece).
Never negative, at most 3 decimal places, never rounded silently.

### Used by
Stock ledger, stock balance, FEFO allocation, every document line (Step 7 onward).
Stored via `QtyConverter` in columns of type `DECIMAL(19,4)`. `Money.times(Qty)` uses it for line totals.

### Rules it guarantees
- `value >= 0` always. `minus()` throws instead of going negative.
- Scale is 3. More decimals throw `IllegalArgumentException` (`RoundingMode.UNNECESSARY`).
- Direction is never in the sign: ledger rows use separate `qty_in` / `qty_out` columns.
- Always the base unit. Box and strip conversions happen *before* creating a Qty (`times(factor)`).

### Before you change it
- [ ] **Never allow negatives "just for adjustments".** Stock adjustments are separate ledger rows
      with `qty_out`. A signed Qty would let negative stock slip through.
- [ ] **Don't switch to rounding.** If a conversion produces more than 3 decimals, the pack-unit
      factor is wrong. Fix the data, not the type.
- [ ] **Calculation scale ≠ storage scale.** `SCALE` (3) is the validation rule. Columns are always
      `DECIMAL(COLUMN_PRECISION, COLUMN_SCALE)` = `DECIMAL(19,4)`, so `SCALE` can grow to 4 with
      **no migration**. Only going beyond 4 needs `ALTER COLUMN`s.
- [ ] **Entities never hard-code numbers:** `@Column(precision = Qty.COLUMN_PRECISION, scale = Qty.COLUMN_SCALE)`.
- [ ] The schema guard test (Step 3) fails if any quantity column isn't `DECIMAL(19,4)`.
- [ ] **Never mix units.** A Qty is always base units. Only display code converts back to boxes and strips.

### Tests
`QtyTest` (unit): `./mvnw -q test -Dtest=QtyTest`

| Test | Proves |
| --- | --- |
| `negativeQuantityIsRejected` | a negative Qty can't be created |
| `moreThanThreeDecimalsIsRejectedNotRounded` | 1.2345 throws; 2.5 becomes 2.500 |
| `cannotTakeOutMoreThanYouHave` | `minus()` beyond what's on hand throws. **Core stock rule.** |
| `packConversion` | strips × factor = base units |
| `lineTotalFromRateAndQty` | `Money.times(Qty)` gives the correct line total |
| `comparisonsAndMin` | ordering, `min()` (used by FEFO), log format |

If `negativeQuantityIsRejected` or `cannotTakeOutMoreThanYouHave` ever fails, stop: negative stock is possible.

### Decisions and open questions
- Base-unit storage: ADR-003 (architecture doc §10.2).
- Box / strip / tablet levels depend on questionnaire B-4. The model supports all three either way.
- Quantity columns are `DECIMAL(19,4)` while Qty allows 3 dp: one decimal of headroom at no extra storage.

---

## `MoneyConverter`, `QtyConverter`
**Path:** `backend/src/main/java/np/pharmaplus/shared/domain/`
**Added in:** Step 2

### What they do
Map `Money` ↔ `DECIMAL(19,4)` and `Qty` ↔ `DECIMAL(19,4)` for JPA/Hibernate.
`autoApply = true` applies them to every entity field of those types automatically.

### Used by
Every entity with a Money or Qty field (Step 3 onward). Nothing calls them directly.

### Rules they guarantee
- Values read from the database go back through `Money.of()` / `Qty.of()`, so rounding,
  scale and non-negative checks run on load too. Bad rows fail loudly.
- Nulls pass through unchanged. Nullability is decided by the entity and the column's `NOT NULL`.

### Before you change them
- [ ] **Column types must be `DECIMAL(19,4)`** for both Money and Qty, using the `COLUMN_PRECISION` /
      `COLUMN_SCALE` constants. A migration with a different type fails the schema guard test.
- [ ] **Don't add logic here** (currency, unit conversion, defaults). Converters only translate;
      rules belong in `Money` / `Qty`.
- [ ] **If loading a row throws `IllegalArgumentException`**, the data is wrong (for example, a
      negative quantity written by manual SQL). Fix the data. Don't loosen the converter.

### Tests
None directly. Covered by entity integration tests from Step 3 onward.

---

## `BaseEntity`
**Path:** `backend/src/main/java/np/pharmaplus/shared/domain/BaseEntity.java`
**Added in:** Step 2

### What it does
Abstract base for every JPA entity: id, optimistic-lock version, and created/updated at/by
audit columns. `@MappedSuperclass`, so it's not a table; its columns appear in each entity's table.

### Used by
Every entity from Step 3 onward (Company, Branch, Product, Batch, documents ...).

### Rules it guarantees
- `id` is a SQL Server `IDENTITY`, assigned on insert. `isNew()` is true until saved.
- Every UPDATE checks `version`. A stale save throws `OptimisticLockingFailureException`
  (mapped to HTTP 409 `CONCURRENT_MODIFICATION` by `GlobalExceptionHandler`).
- `assertVersion(clientVersion)` compares with the version **the client last saw** (409 on mismatch).
  Hibernate alone only compares with the version it just loaded. **Every update from a client must call it first.**
- Audit columns are filled automatically by `JpaAuditingConfig`; `created_*` never change after insert.
- No setters: id, version and audit fields can't be set by application code.
- Equality is by type + id; unsaved entities equal only themselves; `hashCode` is constant per class.

### Required columns in every entity table
```sql
id          BIGINT IDENTITY(1,1) NOT NULL PRIMARY KEY,
version     INT           NOT NULL DEFAULT 0,
created_at  DATETIME2(3)  NOT NULL,
created_by  NVARCHAR(100) NOT NULL,
updated_at  DATETIME2(3)  NOT NULL,
updated_by  NVARCHAR(100) NOT NULL
```
Hibernate runs with `ddl-auto: validate`, so a missing column fails at startup.

### Before you change it
- [ ] **Adding a field here adds a column to EVERY table.** That needs a migration per table. Think twice.
- [ ] **Don't add setters** for id, version or audit fields.
- [ ] **Don't change `equals`/`hashCode`** to compare fields, or to hash the id. Entities in `HashSet`s
      break before and after save.
- [ ] **Don't use this for append-only tables** (stock ledger, audit log, narcotics register). They
      have no version and no updated_* columns, because they're never updated. They get their own,
      smaller mapping.
- [ ] **Switching `version` to SQL Server `rowversion`** needs a different mapping
      (database-generated value) and a migration on every table.
- [ ] `created_by` / `updated_by` are `NVARCHAR`, so the fields carry `@Nationalized`. Without it,
      `ddl-auto: validate` fails at startup ("found nvarchar, expecting varchar").

### Tests
Covered by entity integration tests from Step 3 (save → version 0; update → version 1;
stale update → 409).

### Decisions and open questions
- `int` version managed by Hibernate instead of `rowversion` (architecture doc §4.4 allows either).
- `Instant` audit timestamps stored as UTC in `DATETIME2(3)` (needs `preferred_instant_jdbc_type`
  in `application.yml`, added in File 8).

  ---

## `TimeConfig`
**Path:** `backend/src/main/java/np/pharmaplus/shared/time/TimeConfig.java`
**Added in:** Step 2

### What it does
Registers one `Clock` bean (UTC) for the whole app, and defines `TimeConfig.NEPAL`
(`Asia/Kathmandu`, UTC+05:45) for display and business-day calculations.

### Used by
`JpaAuditingConfig` (audit timestamps); later expiry checks, FEFO, cash closing, reports.

### Rules it guarantees
- One source of "now" for the whole application.
- Stored timestamps are UTC instants.
- The clock ticks in whole milliseconds, matching `DATETIME2(3)`: timestamps in responses equal what's stored.

### Before you change it
- [ ] **Never call `Instant.now()`, `LocalDate.now()` or `LocalDateTime.now()` without a clock**
      in business code. Inject `Clock` and use `Instant.now(clock)` / `LocalDate.now(clock)`.
- [ ] **Business days are Nepal days.** Group daily reports and cash closing by
      `instant.atZone(TimeConfig.NEPAL).toLocalDate()`, never by the UTC date.
      (20:00 UTC = 01:45 next day in Nepal.)
- [ ] **Don't change the bean to the Nepal zone** to "fix" a display issue. Convert at the edge
      (UI/report), keep storage UTC.
- [ ] BS calendar conversion does **not** belong here. It goes in the calendar module (Step 5).
- [ ] **Changing timestamp column precision** (e.g. `DATETIME2(6)`) means changing the tick here too, and vice versa.

### Tests
None directly. Tests that depend on time create `Clock.fixed(...)` and pass it in.

### Decisions and open questions
- Store UTC, display Nepal time: ADR-008 (architecture doc §10.2).
- Fiscal year follows the BS calendar (Shrawan–Asar). Handled in Step 5.

---

## `JpaAuditingConfig`
**Path:** `backend/src/main/java/np/pharmaplus/shared/persistence/JpaAuditingConfig.java`
**Added in:** Step 2

### What it does
Switches on Spring Data JPA auditing so `BaseEntity`'s `created_at/by` and `updated_at/by`
are filled on every save. Supplies **who** (`AuditorAware`) and **when** (`DateTimeProvider`, from the `Clock` bean).

### Used by
Every entity extending `BaseEntity`, automatically via `AuditingEntityListener`.

### Rules it guarantees
- Audit timestamps come from the injected `Clock` (UTC), so they can be tested with `Clock.fixed`.
**Auditor (Step 4, File 10):** the logged-in user's username (`Authentication.getName()`); `system` when no one is
logged in or the user is anonymous. Native/JDBC writes bypass auditing and must set `updated_by` themselves.
The `*_by` columns record first and last writer only; the per-change trail is `audit_log` (F22).

### Depends on (`application.yml`)
```yaml
spring.jpa.properties.hibernate.type.preferred_instant_jdbc_type: TIMESTAMP   # Instant -> DATETIME2
spring.jpa.properties.hibernate.jdbc.time_zone: UTC
```
Without these, Hibernate expects `DATETIMEOFFSET` columns and `ddl-auto: validate` fails at startup.

### Before you change it
- [ ] **Step 4 changes `auditorProvider`** to return the logged-in username from Spring Security.
      Background jobs (no user) must still return a value, such as `"system"` or `"scheduler"`, or inserts fail.
- [ ] **Don't remove `@EnableJpaAuditing`.** Audit columns would stay null and every insert would
      violate `NOT NULL`.
- [ ] **This is not the business audit trail.** These columns say who last touched a row.
      Business events (sale posted, stock adjusted, approvals) go to `audit_log` (Step 5).

### Tests
Covered by entity integration tests from Step 3 (created_at/by filled on insert, updated_at changes on update).

---

## `ErrorCode`, `CommonErrors`, `BusinessException`
**Path:** `backend/src/main/java/np/pharmaplus/shared/error/`
**Added in:** Step 2

### What they do
- `ErrorCode`: interface for a stable code (`code()`) plus HTTP status (`status()`).
- `CommonErrors`: enum of codes every module can use (VALIDATION_FAILED, NOT_FOUND,
  BUSINESS_RULE_VIOLATION, CONFLICT, CONCURRENT_MODIFICATION, INTERNAL_ERROR).
- `BusinessException`: the one exception services throw when a rule says no. Carries a code,
  a user-safe message and optional user-safe `details`.

### Used by
Every service from Step 3 onward. Turned into HTTP responses by `GlobalExceptionHandler` (File 10).

### Rules they guarantee
- Every business error has a stable machine-readable `code`; the UI switches on `code`, never on message text.
- `BusinessException` is unchecked, so it **rolls back `@Transactional` methods** automatically.
- `details` is copied into an unmodifiable map.

### How modules add their own codes
Create an enum in the module, not here:
```java
package np.pharmaplus.inventory.api;
public enum InventoryErrors implements ErrorCode {
    STOCK_UNAVAILABLE(HttpStatus.CONFLICT), BATCH_EXPIRED(HttpStatus.UNPROCESSABLE_ENTITY);
    // constructor, code(), status() same as CommonErrors
}
```

### Before you change them
- [ ] **Codes are an API contract.** Renaming or removing one breaks the React app. Add new codes; deprecate old ones.
- [ ] **Never put module-specific codes in `CommonErrors`.** Shared code must not know about modules.
- [ ] **Never make `BusinessException` a checked exception.** `@Transactional` would stop rolling back on it.
- [ ] **`details` and the message are shown to users.** No SQL, stack traces, internal IDs of other parties, or personal data.
- [ ] **400 vs 422:** malformed input = `VALIDATION_FAILED` (400); valid input that breaks a rule = `BUSINESS_RULE_VIOLATION` or a module code (422/409).
- [ ] **Detail keys must not be `code`, `status`, `title`, `detail`, `instance`, `type` or `errors`.**
      They'd be ignored. Use descriptive keys (`conflictingCode`, `currentVersion`, `locationType`).

### Tests
Covered by `ErrorHandlingIntegrationTest` (File 12).

### Decisions and open questions
- Errors follow RFC 7807 Problem Details with an added `code` field (architecture doc §9.2).
- 422 uses `HttpStatus.UNPROCESSABLE_CONTENT` (RFC 9110 name). `UNPROCESSABLE_ENTITY` is deprecated
  since Spring 7. Don't reintroduce it.

  ---

## `GlobalExceptionHandler`
**Path:** `backend/src/main/java/np/pharmaplus/shared/error/GlobalExceptionHandler.java`
**Added in:** Step 2

### What it does
Turns every exception that escapes a controller into RFC 7807 problem JSON
(`application/problem+json`), with a stable `code` field on our own errors.

### Used by
Every REST controller, automatically (`@RestControllerAdvice`). Nothing calls it directly.

### Mapping
| Thrown | HTTP | `code` |
| --- | --- | --- |
| `BusinessException` | from its `ErrorCode` | its `ErrorCode.code()` + `details` fields |
| `OptimisticLockingFailureException` | 409 | `CONCURRENT_MODIFICATION` |
| `DataIntegrityViolationException`, SQL error 2627/2601 (duplicate key) | 409 | `CONFLICT` (constraint details logged only) |
| `DataIntegrityViolationException`, any other (CHECK, FK, NOT NULL) | 500 | `INTERNAL_ERROR`: validation missed something, a bug |
| `MethodArgumentNotValidException` (`@Valid`) | 400 | `VALIDATION_FAILED` + `errors: [{field, message}]` |
| Spring MVC exceptions (bad JSON, unknown URL, wrong method, type mismatch) | 4xx | `BAD_REQUEST` / `NOT_FOUND` / `METHOD_NOT_ALLOWED` / `UNSUPPORTED_MEDIA_TYPE` / `HTTP_<status>` (added in `handleExceptionInternal`) |
| Anything else | 500 | `INTERNAL_ERROR`, generic message, full stack trace logged at ERROR |

### Rules it guarantees
- Clients never see stack traces, SQL, class names or exception messages from unexpected errors.
- Business rejections log at INFO; unexpected exceptions log at ERROR.
- All invalid fields are returned in one response.
- **Every** error response has a `code`, including Spring MVC's own.
- `BusinessException` details can't overwrite standard fields (`type`, `title`, `status`, `detail`,
  `instance`, `code`, `errors`): they're skipped, and `code` is always set last.
- Framework wording ("No static resource ...") is replaced with a plain message.

### Before you change it
- [ ] **Step 4 (security) must add handlers** for `AccessDeniedException` (403) and
      `AuthenticationException` (401). Otherwise the catch-all turns them into 500s.
- [ ] **Never return `ex.getMessage()` from the catch-all** or from any non-`BusinessException`.
- [ ] **New exception type?** Prefer throwing `BusinessException` with a module `ErrorCode` over
      adding a new handler here.
- [ ] **Changing the JSON shape** (field names, `errors` structure) breaks the React app's error handling.
- [ ] **Step 5 adds `correlationId`** to every problem response, so users can quote it to support.

### Tests
`ErrorHandlingIntegrationTest` (File 12): 422, 404, 400 and 500 responses, and that 500 leaks nothing.

### Decisions and open questions
- RFC 7807 Problem Details + `code` (architecture doc §9.2).

---

## `Text`
**Path:** `backend/src/main/java/np/pharmaplus/shared/domain/Text.java`
**Added in:** Step 3

### What it does
Static helpers entities use to normalise input: `code()` (trim + upper-case + `A-Z0-9_-`, 2–20),
`required()` / `optional()` (trim, blank → null for optional, max length), `digits()` (exactly n digits).

### Used by
Entity constructors and update methods: Company, Branch, Location; later Product, Supplier, Customer.

### Rules it guarantees
- Codes match the database `ck_*_code` rule exactly.
- No value longer than its column reaches SQL Server (no "would be truncated" 500s).
- Upper-casing uses `Locale.ROOT`, so results are the same on every server locale.

### Before you change it
- [ ] **The code pattern must equal the `ck_*_code` constraints** in the migrations, and `CODE_INPUT_REGEX`
      (used by DTOs) must accept the same codes (plus lower case and surrounding spaces). Change all three together.
- [ ] **Always `Locale.ROOT`** for `toUpperCase`/`toLowerCase` on data.
- [ ] It throws `IllegalArgumentException` (→ 500). User-facing validation belongs in DTOs (`@Valid` → 400);
      this is the backstop. If users hit these errors, a DTO is missing a constraint.

### Tests
TextTest(unit):./mvnw -q test -Dtest=TextTest. Code limits vs OrganizationLimitsare also checked in SchemaGuardIntegrationTest

---

## `OpenApiConfig` (+ docs security chain in `SecurityConfig`)
**Path:** `backend/src/main/java/np/pharmaplus/shared/web/OpenApiConfig.java`
**Added in:** Step 5, File 3

springdoc-openapi (3.x = Boot 4 line). `/v3/api-docs` (OpenAPI JSON) and `/swagger-ui.html`, generated from controllers + DTOs.
**Off by default** (`PP_API_DOCS_ENABLED`, default `false`); on in `application-local.yml`. Docs paths have their own
`@Order(1)` security chain: public, stateless, CSP allowing Swagger UI's own scripts; the API keeps `default-src 'none'`.
Used by the frontend to generate TypeScript types (Step 5, File 5).

### Before you change it
- [ ] Never enable in production.
- [ ] Keep `springdoc.version` on the line matching the Spring Boot major.
---

## Settings contract: `SettingKey`, `Settings`, `InvalidSettingValueException`
**Path:** `backend/src/main/java/np/pharmaplus/shared/settings/`
**Added in:** Step 7, File 1 (moved from `platform.api` so identity can read settings without depending on platform)

### What it does
`SettingKey` is the registry of every admin-adjustable value: stored key, type (`INTEGER` / `DECIMAL`), default, min, max,
and whether any signed-in user may see it. `Settings` is the read interface other modules use; `platform.internal.SettingsService`
implements it.

| Key | Type | Default | Range | Client-visible | Used by |
| --- | --- | --- | --- | --- | --- |
| `security.session.idle-timeout-minutes` | int | 10 | 5–120 | yes | login: each session's idle timeout |
| `security.lockout.max-attempts` | int | 5 | 3–10 | **no** | `LoginAttemptService` |
| `security.lockout.duration-minutes` | int | 15 | 5–1440 | **no** | `LoginAttemptService` |
| `security.password.min-length` | int | 10 | 10–64 | yes | `PasswordPolicy` (new passwords only) |
| `sales.discount.max-without-override-percent` | decimal (2 dp) | 5 | 0–100 | yes | POS (Step 11) |
| `pos.offline.max-pending-sales` | int | 500 | 0–5000 | yes | offline POS |
| `pos.offline.max-hours` | int | 24 | 0–72 | yes | offline POS |
| `platform.calendar.review-days-before` | int | 30 | 7–90 | no | `CalendarReadinessService` |

### Rules it guarantees
- **Ranges are security floors.** An admin can't set the password minimum below 10 or turn lockout off.
- `normalize(raw)` validates admin input and returns the canonical stored form; errors carry a reason
  (`NOT_A_NUMBER`, `TOO_PRECISE`, `OUT_OF_RANGE`).
- `parseStored(stored)` never throws: a corrupt stored value falls back to the default.
- `Settings.intValue` refuses decimal settings (programming error).

### Before you change it
- [ ] **Never rename or remove a key after release.** The key string is what's stored; renaming silently resets it.
- [ ] Adding a setting = one enum constant (+ its row in the table above). No migration.
- [ ] Lowering a floor is a security decision: say why in the commit and in ADR-018.
- [ ] Lockout values stay `clientVisible = false` (they'd tell an attacker how many guesses are free).

### Tests
`SettingKeyTest` (every key: default valid, fits the DB CHECK; floors; canonical form; bad input).

---

## Audit contract: `AuditLog`, `AuditEvent`, `AuditAction`
**Path:** `backend/src/main/java/np/pharmaplus/shared/audit/`
**Added in:** Step 7, File 4a

### What it does
The one way any module writes to the audit log. `platform.internal.JdbcAuditLog` implements it.

```java
audit.record(AuditEvent.of(AuditAction.USER_UNLOCKED).entity("AppUser", user.getId()));
audit.record(AuditEvent.of(AuditAction.SETTING_CHANGED).entity("Setting", key)
        .before(Map.of("value", "5")).after(Map.of("value", "6")));
audit.recordIndependently(AuditEvent.of(AuditAction.OVERRIDE_REJECTED).after(details));   // kept even if the request fails
```

### Rules it guarantees
- `record` = part of the caller's transaction (no entry for a change that rolled back). `recordIndependently` = own transaction.
- **No secrets:** keys matching password / hash / secret / token / session / cookie / otp (case-insensitive) are refused
  with `IllegalArgumentException`. Tests catch a violation before it ships.
- before/after hold **only the fields that matter**, never whole entities. Null values are allowed.
- `reason` is cut to 500 characters; `entityType` (≤ 60) and `entityId` (≤ 64) that don't fit are rejected.
- Actor, client IP and correlation ID are filled in by the writer. Only login and override approval set the actor explicitly.

### Before you change it
- [ ] **Never rename an `AuditAction`** after release (the name is stored and filtered on). Add new ones.
- [ ] A rejection that must be kept (security-relevant denial) uses `recordIndependently`.
- [ ] Use `LinkedHashMap` when a value can be null (`Map.of` throws on null).
- [ ] Never put what the user typed for a username or password into an audit row unless it's a known account.

### Tests
`AuditEventTest`; writer behaviour in `AuditLogIntegrationTest`; call sites in `AuditTrailIntegrationTest` and per-module tests.
Unit tests use `RecordingAuditLog` (test sources).

---

## Calendar contract: `BsDate`, `FiscalYear`, `BsCalendar`, `BsCalendarTable`, `CalendarStatus`, `CalendarErrors`
**Path:** `backend/src/main/java/np/pharmaplus/shared/calendar/`
**Added in:** Step 7, Files 5a and 5b

### What it does
| Type | Role |
| --- | --- |
| `BsDate` | record (year, month 1–12, day 1–32); `parse("2082-04-01")`, `toString()` in the same form, ordered |
| `FiscalYear` | Nepal's fiscal year: 1 Shrawan (month 4) to the last day of Asar; `of(date)`, `label()` = `"2082/83"`, `firstDay()` |
| `BsCalendar` | interface: `toBs`, `toAd`, `daysInMonth`, `statusOf`, `hasDataFor`, `today()` (Nepal), `fiscalYearOf`, `lastDayOf(fy)`; constant `NEPAL` = `Asia/Kathmandu` |
| `BsCalendarTable` | the pure converter over loaded year data (no Spring, no I/O); validates the data on construction |
| `CalendarStatus` | `OFFICIAL` / `PUBLISHED_SOURCES` / `PROJECTED` |
| `CalendarErrors` | `BS_DATE_OUT_OF_RANGE` (422), `INVALID_BS_DATE` (422) |

### Rules it guarantees
- **Never guesses:** outside the loaded years → `BS_DATE_OUT_OF_RANGE`; a day that doesn't exist → `INVALID_BS_DATE`.
- Broken data (gap between years, wrong start date, month outside 29–32) → `IllegalStateException` at construction,
  which stops the application at startup.
- Fiscal-year boundary: 2082-03-32 → FY 2081/82; 2082-04-01 → FY 2082/83.

### Before you change it
- [ ] Business dates are Nepal dates: use `BsCalendar.today()` or `LocalDate.now(clock.withZone(BsCalendar.NEPAL))`, never plain `LocalDate.now()`.
- [ ] Don't add arithmetic shortcuts (e.g. "BS = AD + 57 years"); always go through the table.
- [ ] The fiscal-year label format is printed on IRD documents. Changing it changes invoice numbers (File 6).

### Tests
`BsCalendarTableTest` (anchor dates incl. the FY boundary, every day 2080–2083 round-trips, broken data, out of range),
`CalendarHttpIntegrationTest` (the seeded table, every day 2070–2090).

## Numbering contract: `DocType`, `DocumentNumbers`, `DocumentNumber`, `NumberPattern`, `NumberingErrors`
**Path:** `backend/src/main/java/np/pharmaplus/shared/numbering/` · **Added in:** Step 7, File 6b
`DocumentNumbers.next(companyId, branchId, type, documentDate)` → `DocumentNumber(value, sequence, fiscalYear, seriesId)`.
`NumberPattern.parse(pattern, width)` validates (reasons: BLANK, TOO_LONG, WIDTH_OUT_OF_RANGE, UNKNOWN_TOKEN, SEQ_COUNT,
FISCAL_YEAR_COUNT, INVALID_CHARACTERS, NUMBER_TOO_LONG) and renders: `SI-{FY_SHORT}-{SEQ}`, width 6 → `SI-82/83-000001`.
Errors: `SERIES_NOT_CONFIGURED`, `SERIES_EXHAUSTED`, `INVALID_PATTERN` (422), `SERIES_IN_USE`, `DUPLICATE_SERIES` (409).
- [ ] Never rename a `DocType` (stored). Must be called inside the posting transaction (ADR-019).
