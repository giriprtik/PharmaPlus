# Platform module

Admin settings, the audit log and the Bikram Sambat calendar. Package: `np.pharmaplus.platform`.
Decision record: [ADR-018 Platform services](../adr/ADR-018-platform-services.md) (amends ADR-013).

The **contracts** other modules use live in the shared kernel (`shared.settings`, `shared.audit`, `shared.calendar`,
see [shared-kernel.md](shared-kernel.md)). This module only **implements** them, so identity and organization can
use settings, audit and the calendar without depending on platform (platform depends on `identity.api`).

---
> **How the pieces fit (read this first)**
> - **Settings:** `SettingKey` (code: type, default, min/max) ← `app_setting` (only admin-changed values)
>   → `SettingsService` (30 s snapshot) → `Settings` interface → identity (lockout, password minimum, idle timeout), POS later.
> - **Audit:** any service → `AuditLog.record(...)` (same transaction) or `recordIndependently(...)` (own transaction)
>   → `JdbcAuditLog` → `audit_log` (append-only) → `AuditQueryService` → `GET /api/v1/audit`.
> - **Calendar:** `bs_calendar_year` → `JdbcBsCalendar` (in memory, `BsCalendarTable`) → `BsCalendar` interface
>   → conversions, fiscal year, `doc_series` (File 6). `CalendarReadinessService` warns admins before each New Year.

## Endpoints
| Endpoint | Access | Result |
| --- | --- | --- |
| `GET /api/v1/settings` | `platform.settings.manage` GLOBAL | every setting: value, default, min, max, changed, version |
| `PUT /api/v1/settings/{key}` `{value, version}` | same | 200 setting; 404 `UNKNOWN_SETTING`; 422 `INVALID_SETTING_VALUE`; 409 stale version |
| `POST /api/v1/settings/{key}/reset` `{version}` | same | 200 setting back at default |
| `GET /api/v1/settings/client` | any signed-in user | `{key: value}` for client-visible settings only |
| `GET /api/v1/audit` | `platform.audit.read` GLOBAL | filtered page, newest first, `hasMore` |
| `GET /api/v1/calendar/today` | any signed-in user | today in Nepal: BS, AD, fiscal year and its bounds, data status |
| `GET /api/v1/calendar/to-bs?date=2025-07-17` | any signed-in user | BS date, fiscal year, status |
| `GET /api/v1/calendar/to-ad?date=2082-04-01` | any signed-in user | AD date, fiscal year, status |
| `GET /api/v1/calendar/years/{year}/months` | any signed-in user | 12 month lengths (date pickers) |
| `GET /api/v1/calendar/readiness` | `platform.settings.manage` GLOBAL | OK / REVIEW_NEEDED / CRITICAL + findings |
| `GET /api/v1/calendar/years` | same | every loaded year with status and version |
| `POST /api/v1/calendar/years/{year}/confirm` `{version}` | same | marks the year OFFICIAL (audited) |
| anything else under `/settings`, `/audit`, `/calendar` | — | 403 (`denyAll`) |

---

## `V008__app_setting.sql`
**Path:** `backend/src/main/resources/db/migration/V008__app_setting.sql`
**Added in:** Step 7, File 1

### What it does
Creates `app_setting`: one row per **admin-changed** setting (`setting_key` unique, `setting_value`, `BaseEntity` columns).
No row = the default from `SettingKey` applies. Reset = delete the row.

### Rules
- `ck_app_setting_key`: lowercase letters, digits, dots and hyphens only. Hyphens are stripped before the `LIKE`
  (`REPLACE(...)`), because a `-` inside `[...]` is a range character in SQL Server. Binary collation, so `A-Z` never slips in.
- `ck_app_setting_value`: never empty.
- Values are stored in canonical form (`"007"` → `"7"`, `"5.50"` → `"5.5"`).

### Before you change it
- [ ] Never seed default values here. Defaults live in `SettingKey`, so a release can add a setting without a data migration.
- [ ] Regression: the first version of this CHECK rejected every real key (hyphen inside `[...]`).
      `SettingsServiceIntegrationTest.everyRegisteredKeyIsAcceptedByTheDatabase` guards it.

---

## `V009__platform_settings_permission.sql`, `V010__platform_audit_read.sql`
**Added in:** Step 7, Files 2 and 4c

| Permission | Granted to | Scope required by the endpoints |
| --- | --- | --- |
| `platform.settings.manage` | SYSTEM_ADMIN, OWNER | GLOBAL (settings and calendar data are installation-wide) |
| `platform.audit.read` | SYSTEM_ADMIN, OWNER | GLOBAL (audit rows have no company yet, F69) |

V010 also adds `ix_audit_log_occurred (occurred_at)` and `ix_audit_log_action (action, occurred_at)` for the audit viewer.

### Before you change it
- [ ] OWNER holds every permission except `system.health.details` (`IdentitySeedIntegrationTest`). A new permission
      goes to OWNER too unless it's deliberately excluded (then update that test with the reason).

---

## `PlatformErrors`, `SettingDtos`, `AuditDtos`, `CalendarDtos`
**Path:** `backend/src/main/java/np/pharmaplus/platform/api/`
**Added in:** Step 7

| Code | Status | When |
| --- | --- | --- |
| `UNKNOWN_SETTING` | 404 | no such key |
| `INVALID_SETTING_VALUE` | 422 | details: `setting`, `reason` (`NOT_A_NUMBER` / `TOO_PRECISE` / `OUT_OF_RANGE`), `min`, `max` |
| `BS_DATE_OUT_OF_RANGE` | 422 | (`CalendarErrors`, shared) no calendar data for that date; details: `minAd`, `maxAd`, `minBsYear`, `maxBsYear` |
| `INVALID_BS_DATE` | 422 | (`CalendarErrors`, shared) e.g. 2082-01-32 when Baisakh has 31 days |

DTOs are records; `SettingView.version` and `YearView.version` are what the client sends back (null for a setting at its default).

---

## `AppSetting`, `AppSettingRepository`
**Path:** `backend/src/main/java/np/pharmaplus/platform/internal/`
**Added in:** Step 7, File 2
Entity over `app_setting` (extends `BaseEntity`); `findByKey(String)`.

---

## `SettingsService`
**Path:** `backend/src/main/java/np/pharmaplus/platform/internal/SettingsService.java`
**Added in:** Step 7, File 2 (audit in File 4b)

### What it does
Implements `shared.settings.Settings` (what other modules read) and the admin operations (list, update, reset).

### Rules it guarantees
| Rule | How |
| --- | --- |
| Values are always valid | `SettingKey.normalize` before saving; a corrupt stored value falls back to the default (never crashes login) |
| No lost updates | `version` must match: `null` while at the default, the row's version afterwards; mismatch → 409 |
| Two admins setting the same default at once | the second insert hits `uq_app_setting_key` → `DuplicateKeyException` → 409. **Only** duplicate-key errors are turned into 409; any other constraint error stays a real error |
| Fast reads | 30 s in-memory snapshot; cleared **after commit** on this server; other servers converge within 30 s |
| Every change audited | `SETTING_CHANGED` / `SETTING_RESET` with before/after value |
| Admin list is never stale | `all()` reads the table directly, not the snapshot |

### Before you change it
- [ ] Never catch `DataIntegrityViolationException` broadly here. Regression: a broken CHECK constraint once showed up as
      "optimistic locking failed".
- [ ] Tests that change a setting must restore defaults (`SettingsTestSupport.resetAll()`), because every test class shares the app context.

---

## `SettingsController`, `PlatformAccessRules`
**Added in:** Step 7, Files 2, 4c, 5b
`PlatformAccessRules` maps every endpoint in the table above and ends each prefix with `denyAll()`.
Its `global(permission)` helper is a copy of the one in `OrganizationAccessRules` (F65).

### Before you change it
- [ ] Settings, audit and calendar admin are **GLOBAL-only** by design. A company-scoped variant needs data that knows its company (F64, F69).
- [ ] A new platform endpoint needs a rule here and a 403 test; otherwise `denyAll()` blocks it.

---

## `JdbcAuditLog`
**Path:** `backend/src/main/java/np/pharmaplus/platform/internal/JdbcAuditLog.java`
**Added in:** Step 7, File 4a

### What it does
Implements `shared.audit.AuditLog` with plain `INSERT`s into `audit_log` (append-only: no entity, no updates).

| Column | Filled from |
| --- | --- |
| `actor_id`, `actor_name` | `event.actor()` if given (login, override approval), else the signed-in `PharmaUserPrincipal`, else `"system"` |
| `action`, `entity_type`, `entity_id`, `reason` | the event |
| `before_json`, `after_json` | the event's maps, serialised with Jackson; `NULL` when empty |
| `correlation_id` | one random UUID per HTTP request (request attribute), shared by every row that request writes; `NULL` outside a request |
| `client_ip` | `request.getRemoteAddr()`: the real client IP behind nginx (see deployment.md, "Client IP behind nginx") |
| `occurred_at` | database default `SYSUTCDATETIME()` |

### Rules it guarantees
- `record()` joins the caller's transaction (`REQUIRED`): a rolled-back change leaves no entry.
- `recordIndependently()` uses `REQUIRES_NEW`: kept even if the caller then fails (rejected overrides).
- Inside methods that already run `REQUIRES_NEW` (`LoginAttemptService`), plain `record()` is correct.

### Before you change it
- [ ] The database denies `UPDATE`/`DELETE` on `audit_log` to `pp_runtime` (V001). Never grant them.
- [ ] Never log what's in the event maps at INFO; they can contain names and emails.

---

## Where audit entries are written (Step 7, File 4b)
| Action | Written by | Transaction | Actor | Notes |
| --- | --- | --- | --- | --- |
| `LOGIN_SUCCEEDED` | `LoginAttemptService.recordSuccess` | own (`REQUIRES_NEW`) | the user | |
| `LOGIN_FAILED` | `LoginAttemptService.recordFailure` | own | `anonymous` | entity = the user if the username exists; an **unknown typed username is never stored** (people type passwords into that box) |
| `LOGOUT` | `AuthController.logout` | caller | the user | written before the session ends |
| `PASSWORD_CHANGED` | `PasswordService` | caller | the user | voluntary and forced changes |
| `USER_CREATED`, `ROLE_GRANTED` | `UserAdminService.create`, `.grant`, `FirstAdminBootstrap` | caller | admin / `system` | grants carry role, scope (`BRANCH:3`) and the scope name **as it was then** |
| `ROLE_REVOKED`, `USER_PROFILE_UPDATED`, `USER_PASSWORD_RESET`, `USER_UNLOCKED`, `USER_DEACTIVATED`, `USER_ACTIVATED` | `UserAdminService` | caller | admin | profile: before/after username, display name, email. Reset: never the password |
| `OVERRIDE_APPROVED` | `OverrideService.approve` | caller | **the supervisor** | after: action, target, location, cashier |
| `OVERRIDE_REJECTED` | `OverrideService.approve` | **independent** | the cashier | the typed supervisor username is not stored |
| `OVERRIDE_USED` | `OverrideService.consume` | caller | the consumer | only successful consumption |
| `COMPANY_*`, `BRANCH_*`, `LOCATION_*` (`CREATED`/`UPDATED`) | `OrganizationService` | caller | admin | before/after = the response DTO's business fields (id, version, audit columns dropped) |
| `SETTING_CHANGED`, `SETTING_RESET` | `SettingsService` | caller | admin | before/after value |
| `CALENDAR_YEAR_CONFIRMED` | `CalendarAdminService.confirm` | caller | admin | before/after status |

Not yet written: `ACCOUNT_LOCKED` (F68).

---

## `AuditQueryService`, `AuditController`
**Added in:** Step 7, File 4c

`GET /api/v1/audit?from&to&action&actorId&entityType&entityId&page&size`

| Rule | Detail |
| --- | --- |
| Defaults | last 30 days, newest first (`ORDER BY id DESC`; the id grows with time and is the clustered key), 50 per page |
| Limits | `size` 1–200, `page` 0–10 000, `entityType` ≤ 60, `entityId` ≤ 64; `from` after `to` → 400 `VALIDATION_FAILED` |
| Paging | fetches `size + 1` rows → `hasMore`; no total count (counting a large table on every page is slow) |
| Times | stored UTC; bound and read as UTC `LocalDateTime` (never through the JVM's time zone) |
| SQL | WHERE clause built from fixed fragments; values only as parameters |
| Output | `before`/`after` as JSON objects |

### Before you change it
- [ ] No `@Validated` on the controller: Spring MVC validates `@Min`/`@Max` parameters itself (400). With `@Validated`, a proxy
      throws `ConstraintViolationException` instead, which becomes 500 (F70). Regression: `badParametersAre4xx_notServerErrors`.

---

## `V011__bs_calendar.sql`
**Path:** `backend/src/main/resources/db/migration/V011__bs_calendar.sql`
**Added in:** Step 7, File 5a

### What it does
`bs_calendar_year`: one row per BS year, 2070–2090: `bs_year`, `ad_start_date` (1 Baisakh), `d01`–`d12` (month lengths),
`status`, `BaseEntity` columns. Seeded from the team's adbs library data (`dhiraj-var/adbs`, `nepali_dates.csv`).

| Status | Meaning | Seeded for |
| --- | --- | --- |
| `OFFICIAL` | checked against the printed official calendar | none yet (F72, Q-CAL-1) |
| `PUBLISHED_SOURCES` | independent published datasets agree; not checked by us | 2070–2083 |
| `PROJECTED` | future year; not officially published, sources disagree | 2084–2090 |

### Rules
- Month lengths 29–32 (CHECK). `bs_year` and `ad_start_date` unique.
- Each row's start date must equal the previous start plus the previous year's days. Checked when the app starts
  (`BsCalendarTable`): **the application refuses to start on broken data**.

### Before you change it
- [ ] Corrections and new years come as a **new migration** (or the future admin screen, F71). Never edit V011.
- [ ] When a year changes here, change it in adbs too (Q-CAL-4), or the team's systems will disagree.
- [ ] Data provenance and the per-year checklist: [notes/questions-for-ramesh-sir.md](../notes/questions-for-ramesh-sir.md) (Q-CAL-1).

---

## `JdbcBsCalendar`
**Path:** `backend/src/main/java/np/pharmaplus/platform/internal/JdbcBsCalendar.java`
**Added in:** Step 7, File 5b

Implements `shared.calendar.BsCalendar`. Loads `bs_calendar_year` once into a `BsCalendarTable` and keeps it in memory
(the data changes once a year). `reload()` makes the next use re-read the table (called after a year is confirmed).
Loaded at `ApplicationReadyEvent`, so broken data stops startup instead of failing at the first sale.
`today()` = `LocalDate.now(clock in Asia/Kathmandu)` converted to BS.

### Before you change it
- [ ] Business dates are **Nepal dates**. Never use `LocalDate.now()` without the Nepal zone: at 00:15 NPT the UTC date is still yesterday.

---

## `CalendarReadinessService`
**Path:** `backend/src/main/java/np/pharmaplus/platform/internal/CalendarReadinessService.java`
**Added in:** Step 7, File 5b

### What it does
Answers "is the calendar ready for what's coming?" for the admin banner, and logs a warning daily.

| Finding | When | Level |
| --- | --- | --- |
| `TODAY_OUT_OF_RANGE` | today itself has no data | CRITICAL |
| `NEXT_YEAR_MISSING` | within the window before 1 Baisakh, and next year has no data (dating stops on New Year's day) | CRITICAL |
| `NEXT_YEAR_UNCONFIRMED` | within the window, next year isn't `OFFICIAL` | REVIEW_NEEDED |
| `CURRENT_YEAR_UNCONFIRMED` | this year isn't `OFFICIAL` (any time of year) | REVIEW_NEEDED |

Window = setting `platform.calendar.review-days-before` (default 30, 7–90).
Runs at startup and every day at 06:00 Asia/Kathmandu: CRITICAL → `ERROR` log line, REVIEW_NEEDED → `WARN`.
Until Ramesh sir's check (Q-CAL-1), every startup logs `BS calendar review needed` because 2083 is `PUBLISHED_SOURCES`. That's correct.

### Before you change it
- [ ] Scheduling needs `@EnableScheduling` (`PlatformSchedulingConfig`).
- [ ] Email/SMS delivery is F73. Until then: banners and log lines.

---

## `CalendarAdminService`, `BsCalendarYear`, `BsCalendarYearRepository`
**Added in:** Step 7, File 5b

`confirm(year, version)`: version must match (409), marks the year `OFFICIAL`, audits `CALENDAR_YEAR_CONFIRMED`, reloads the
calendar after commit. Confirming an already-`OFFICIAL` year changes nothing and writes no audit row.
**Confirming never changes month lengths.** If the printed calendar differs: don't confirm; support fixes it by migration (F71).
`BsCalendarYear` maps only `bs_year` and `status`; month lengths are read with plain SQL.

---

## `CalendarController`
**Added in:** Step 7, File 5b
BS dates in query strings use `yyyy-mm-dd` (`2082-04-01`); a malformed one → 400 `VALIDATION_FAILED`.
`/today` returns `fiscalYearEnd: null` only if next year's data is missing (readiness is then CRITICAL), instead of failing.

---

## `PlatformSchedulingConfig`
**Added in:** Step 7, File 5b
`@EnableScheduling` for platform checks. If another module already enables scheduling, keep only one.

---

## Troubleshoot
| Symptom | Cause | Fix |
| --- | --- | --- |
| App won't start: `BS ... starts ... but BS ... ends the day before ...` | calendar data doesn't add up | fix the year with a new migration; check the row against the printed calendar |
| `BS_DATE_OUT_OF_RANGE` for a real date | date outside 2070–2090 | add years by migration (Q-CAL-3 for old data) |
| Log: `BS calendar review needed` | a year isn't `OFFICIAL` yet | expected until Q-CAL-1 is done; then confirm the years |
| Log: `BS calendar needs attention NOW` | next year's data is missing and New Year is near | add next year's data before 1 Baisakh |
| A setting change doesn't show on another server | 30 s snapshot | wait 30 s |
| Audit shows nginx's IP | forwarded headers not trusted | see deployment.md, "Client IP behind nginx" |

## `V013__doc_series.sql`, `JdbcDocumentNumbers` (Step 7, File 6b)
Series (`doc_series`: company, optional branch, `doc_type`, pattern, width) and counters (`doc_series_counter`: series, BS
fiscal year, `next_no`). `next(company, branch, type, documentDate)` runs **only inside the caller's transaction**:
find series (branch beats company) → lock/create the year's counter → `UPDATE … OUTPUT deleted.next_no`. Rollback = number returned.
Native SQL sets `version`, `updated_at`, `updated_by` itself (standards §1). `DENY DELETE` on both tables. Decision: ADR-019.

### Before you change it
- [ ] Never call `next()` before the posting's checks pass in a way that commits separately: one transaction, or numbers leak.
- [ ] Never add `REQUIRES_NEW` here: that would make numbering gap-prone.
- [ ] A new `DocType` needs a migration extending `ck_doc_series_doc_type` (`everyDocTypeIsAllowedByTheDatabase` fails otherwise).

## `V014`, `DocSeries`, `DocSeriesRepository`, `DocSeriesService`, `NumberingController` (Step 7, File 6c)
Series admin: list with this fiscal year's next number (preview), issued count, `inUse`; create (company-wide or a branch
of the same company; duplicate → 409 `DUPLICATE_SERIES`, including the race via `uq_doc_series_scope`); change pattern/width
**only while no number was ever issued** (409 `SERIES_IN_USE`; checked under the counter lock, ADR-019 N9); no delete.
Audited: `DOC_SERIES_CREATED`, `DOC_SERIES_UPDATED`. Branch of another company → 404 (never confirms it exists).
- [ ] Never allow a format change after first use, even "just the prefix": printed numbers must stay reproducible.
