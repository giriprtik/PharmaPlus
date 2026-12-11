# Testing

How tests are organised and what infrastructure they share. Tests live in `backend/src/test/java`,
in the same package as the code they test.

| Kind | Example | Needs Docker | Speed | Run |
| --- | --- | --- | --- | --- |
| Unit | `MoneyTest`, `QtyTest` | No | ms | `./mvnw -q test -Dtest='MoneyTest,QtyTest'` |
| Integration | `*IntegrationTest` (extend `AbstractIntegrationTest`) | Yes | ~30–60 s first, then seconds | `./mvnw test` |

**Test data rule:** integration tests share one database. Each test creates its own data with unique
codes/PANs and never depends on another test or on run order.
- Test data must be unique across ALL test classes (they share one database): use `unique("prefix")` from `AbstractIntegrationTest`.
- **Global state must be restored.** Settings and calendar data are installation-wide and every test class shares one app
  context. A test that changes a setting calls `SettingsTestSupport.resetAll()` in `@AfterEach`; a test that changes calendar
  data restores it and calls `JdbcBsCalendar.reload()`. A leaked change (e.g. lockout = 3) breaks unrelated tests later.
- **Every `@SpringBootTest` class uses exactly** `@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)`,
  so Spring reuses one cached context. `AbstractIntegrationTest` itself has no `@SpringBootTest` (it only starts the database);
  a class without the annotation gets `null` for every `@Autowired` field.
- **One test class per file**, file name = class name. A package-private class can sit in any file, so a pasted class can
  silently replace another one's content. (Regression: `AuditTrailIntegrationTest` once overwrote `AuditLogIntegrationTest`.)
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

---

## `OrganizationIntegrationTest`
**Path:** `backend/src/test/java/np/pharmaplus/organization/internal/OrganizationIntegrationTest.java`
**Added in:** Step 3

Every organization rule through real HTTP + real SQL Server, plus database backstops as `pp_app`.

| Test | Proves |
| --- | --- |
| `createCompany_returns201WithLocation_normalisedCode_andAuditFields` | 201, `Location`, code normalised, version 0, audit fields |
| `timestampsInResponsesEqualWhatIsStored` | **Regression:** clock precision matches `DATETIME2(3)` |
| `duplicateCompanyCode_ignoringCase_is409WithStableCode` | 409 `DUPLICATE_CODE`. **Regression:** `code` not overwritten by details |
| `duplicatePan_is409` | 409 `DUPLICATE_PAN` |
| `invalidCompany_is400ListingEveryBadField` | 400 lists all bad fields at once |
| `staleVersion_is409_andDoesNotOverwrite` | optimistic locking end to end |
| `missingActive_is400_neverASilentDeactivation` | `Boolean` + `@NotNull` trap |
| `put_clearsOmittedOptionalFields` | documents PUT semantics |
| `branchOfAnotherCompany_is404` | IDOR protection |
| `branchUnderInactiveCompany_is422` | `PARENT_INACTIVE` |
| `deactivatingCompanyWithActiveBranches_is422` | `HAS_ACTIVE_CHILDREN` (company) |
| `deactivatingBranchWithActiveLocations_is422` | `HAS_ACTIVE_CHILDREN` (branch) |
| `quarantineLocationCannotAllowSale_is422` | `SALE_NOT_ALLOWED` by type |
| `inactiveLocationCannotAllowSale_is422` | `SALE_NOT_ALLOWED` when inactive |
| `springMvcErrorsHaveACode_andNoFrameworkWording` | **Regression:** codes on Spring errors |
| `appLoginCannotDeleteMasterData` | `DENY DELETE` on master tables |
| `databaseRejectsInvalidRowsEvenWithoutJava` | CHECK constraints are the backstop |

**Before you change it:**
- Each test creates its own data with `uniqueCode()` / `uniquePan()`. Never rely on another test's rows or on order.
- A new business rule in `OrganizationService` = a new test here, in the same commit.
- Never delete a test marked **Regression** without understanding the bug it guards.

---

## `TextTest`
**Path:** `backend/src/test/java/np/pharmaplus/shared/domain/TextTest.java`
**Added in:** Step 3

Unit tests for `Text`: normalisation, valid/invalid codes, Turkish-locale upper-casing, DTO regex agreement,
required/optional/digits. Changes `Locale.getDefault()` temporarily and always restores it (`try/finally`).

---

## `SchemaGuardIntegrationTest`
**Path:** `backend/src/test/java/np/pharmaplus/platform/SchemaGuardIntegrationTest.java`
**Added in:** Step 3

Checks the real schema (all tables, including future ones) against standards §1:

| Test | Rule |
| --- | --- |
| `mutableTablesHaveTheBaseEntityColumns` | id/version/created_*/updated_* with exact types, NOT NULL |
| `decimalColumnsUseTheMoneyAndQtyStorageType` | every decimal is `DECIMAL(19,4)` |
| `noForbiddenColumnTypes` | no float/real/money/datetime/text/ntext/image |
| `everyConstraintIsNamed` | no SQL Server auto-names (`PK__...`) |
| `noCascadingForeignKeys` | no ON DELETE/UPDATE CASCADE |
| `everyForeignKeyColumnIsIndexed` | an index starts with every FK column |
| `organizationColumnLengthsMatchOrganizationLimits` | column lengths = `OrganizationLimits` |
| `codeLimitsMatchTheSharedCodeRule` | `CODE_MIN/MAX` = `Text.code()` rule |

**Before you change it:**
- **Framework-owned tables** (Flyway, Spring Session) are excluded via `FRAMEWORK_TABLES_SQL`. Add one
  only if a library dictates its exact schema, never to silence a failure on our own table.
- **Pure link tables** (two FK columns + composite PK, e.g. `role_permission`) go in `LINK_TABLES`: they're
  exempt from the BaseEntity check only. Anything with extra columns is an entity and needs BaseEntity columns.
- **New append-only table** → add it to `APPEND_ONLY`.
- **New module limits class** → add a `...LengthsMatch...Limits` test like the organization one.
- **A deliberate exception** (e.g. `UnitCost` at `DECIMAL(19,6)`) needs an ADR **and** an explicit allow-list
  entry here, never a weakened check.

  ---

## `PasswordConfigTest`, `IdentityUserDetailsServiceIntegrationTest`
**Paths:** `backend/src/test/java/np/pharmaplus/identity/internal/`
**Added in:** Step 4

| Test | Proves |
| --- | --- |
| `hashesAreBcryptCost12WithAlgorithmPrefix` | `{bcrypt}$2a$12$` format |
| `correctPasswordMatches_wrongDoesNot` | case-sensitive match |
| `samePasswordGivesDifferentHashes_saltedEachTime` | salting |
| `appUserAcceptsEncoderOutputButRejectsRawPasswords` | raw-password guard in `AppUser` |
| `mergesPermissionsAndScopesFromAllActiveGrants` | several grants → merged permissions with scopes |
| `usernameIsNormalisedBeforeLookup` | `" RAM "` finds `ram` |
| `unknownOrMalformedUsernameIsNotFound_withoutSayingWhy` | same generic message |
| `revokedGrantsGiveNoPermissions` | revocation |
| `inactiveUserIsDisabled` / `lockedUserIsLocked` | status flags |
| `hashIsLoadedForLoginButNeverPrinted_andErasable` | hash safety |
| `principalSurvivesSerialization_asSpringSessionStoresIt` | **sessions in SQL Server can store the principal** |

Integration tests create users with real bcrypt (cost 12), so each user takes ~0.25 s to create. Keep user counts small.

---

## Authenticated test requests: `asAdmin(...)` in `AbstractIntegrationTest`
**Added in:** Step 4, File 5

Tests write a logged-in session straight into Spring Session (same attributes a real login writes) and send
`PP_SESSION` + matching `XSRF-TOKEN` cookie and `X-XSRF-TOKEN` header. Wrap any request: `asAdmin(HttpRequest.newBuilder(uri))`.
`createSession(principal, attributes)` makes custom sessions (e.g. an expired one). File 6 adds real-login tests.

## `AbsoluteSessionTimeoutFilterTest`, `SecurityConfigIntegrationTest`
| Test | Proves |
| --- | --- |
| `expiredSessionIsInvalidated_andUserLoggedOut` / `sessionWithinMaxAgeIsKept` | absolute timeout boundary |
| `firstAuthenticatedRequestStampsTheSession` / `anonymousRequestNeverCreatesASession` | stamping; no sessions for anonymous |
| `zeroMaxAgeMeansUnlimited` | 0 = unlimited |
| `anonymousApiRequestIs401_andCreatesNoSession` | deny by default; `NullRequestCache` |
| `healthIsPublic` / `loggedInRequestReachesTheApi` | public path; session works |
| `writeWithoutCsrfTokenIs403` / `writeWithCsrfTokenReachesValidation` | CSRF |
| `sessionOlderThanMaxAgeIsRejected_andDeleted` | filter wired into the chain |
| `timeoutsComeFromConfiguration` | 10 min idle, 24 h max |
| `sessionCookieIsHttpOnlySecureAndSameSiteStrict` / `securityHeadersAreOnEveryResponse` | cookie flags, headers |

---

## `AuthIntegrationTest`
**Path:** `backend/src/test/java/np/pharmaplus/identity/internal/AuthIntegrationTest.java`
**Added in:** Step 4, File 6

Uses the real SPA flow (`GET /csrf` → `POST /login` with the header). Cookies are parsed from `Set-Cookie` by hand, because the
JDK cookie manager won't send `Secure` cookies over http.

| Test | Proves |
| --- | --- |
| `csrfEndpointSetsReadableXsrfCookie` | cookie set, not HttpOnly |
| `loginReturnsUser_setsSessionCookie_andMeWorks` | happy path, HttpOnly session cookie, `/me` |
| `loginWithoutCsrfTokenIs403` | login CSRF protection |
| `everyLoginFailureLooksTheSame` | wrong password / unknown / inactive / locked → identical 401, no session |
| `loginRotatesAnExistingSessionId` | session fixation protection; old ID deleted |
| `loginStampsLoginTime` | absolute timeout starts at login |
| `loginRotatesCsrfToken` | new CSRF token after login |
| `logoutEndsTheSession` | row deleted, old cookie → 401 |
| `meWithoutSessionIs401` | `/me` is protected |
| `invalidLoginBodyIs400_andNeverEchoesThePassword` | validation errors never contain the password |
| `loginRequestNeverPrintsThePassword` | masked `toString()` |
| `unreadableStoredHashIsStillAGeneric401` | a broken hash doesn't reveal the user via a 500 |
| `databaseRejectsHashWithoutAlgorithmPrefix` | the DB constraint blocks raw hashes |
| `fiveWrongPasswordsLockTheAccount_evenForTheRightPassword` | lockout at 5 |
| `successResetsEarlierFailures` | success clears the count, sets `last_login_at` |
| `expiredLockAllowsLoginAgain` | lock ends on time |
| `failuresWhileLockedDoNotExtendTheLock` | attackers can't extend a lock |
| `afterTheLockExpiresTheUserGetsFreshAttempts` | no instant re-lock |
| `parallelWrongPasswordsAreAllCounted` | atomic counting |
| `lockoutFollowsTheMaxAttemptsSetting` (Step 7) | with the setting at 3, the 3rd failure locks (not the 5th) |
| `idleTimeoutIsFixedPerSessionAtSignIn` (Step 7) | default 10 min; a session keeps the timeout it got at sign-in after the setting changes |

`AuthIntegrationTest` restores settings in `@AfterEach` (`SettingsTestSupport.resetAll()`).

---

## `PasswordPolicyTest`, `PasswordChangeIntegrationTest`
**Added in:** Step 4, File 8

| Test | Proves |
| --- | --- |
| `acceptsAGoodPassword` / `rejectsShortPasswords` | basics |
| `minimumCountsCharacters_notBytes` / `maximumCountsUtf8Bytes` | Nepali text handled correctly |
| `rejectsPasswordsContainingTheUsername_ignoringCase` / `shortUsernamesOnlyBlockAnExactMatch` | username rule |
| `rejectsTheCurrentPassword` / `checkThrowsWithTheRulesBroken` | reuse; exception |
| `mustChangeUserIsBlockedFromTheApi_butCanSeeMe` | the gate |
| `changingThePasswordLiftsTheGate_andOnlyTheNewPasswordWorks` | full flow, DB columns |
| `changingThePasswordEndsOtherSessions_keepsThisOne_andRotatesItsId` | session handling |
| `wrongCurrentPasswordIs422_andCountsTowardLockout` | stolen-session guessing is limited |
| `weakNewPasswordIs422WithTheBrokenRules` | violations in the response |
| `changePasswordNeedsCsrf` | CSRF |
| `passwordOver72BytesAtLoginIsAGenericFailure_andCounted` | never reaches bcrypt |
| `changePasswordRequestNeverPrintsPasswords` | masked `toString()` |
| `minimumComesFromSettings` (Step 7) | a 14-character minimum from settings; the error reports `minLength: 14` |

`PasswordPolicyTest` builds the policy with `TestSettings.defaults()` / `TestSettings.with(...)`.

---

## `JpaAuditingConfigTest`, `AuditingIntegrationTest`
**Paths:** `backend/src/test/java/np/pharmaplus/shared/persistence/`
**Added in:** Step 4, File 10

| Test | Proves |
| --- | --- |
| `noOneLoggedInIsSystem` / `anonymousIsSystem` | no user → `system` |
| `loggedInUserIsTheirUsername` | user → username |
| `apiWritesAreStampedWithTheLoggedInUser` | real HTTP write → `created_by`/`updated_by` = `test.admin` in response and DB |

---

## `ScopeAccessTest`, `OrganizationAccessIntegrationTest`
**Added in:** Step 4, File 11

`ScopeAccessTest` covers every scope level × READ/MANAGE with a fake hierarchy. `OrganizationAccessIntegrationTest` uses
custom principals (`createSession`) and empty write bodies: **400 = past security, 403 = stopped**.

| Test | Proves |
| --- | --- |
| `globalStaffCanRead_butNotCreate_andDenialIsProblemJson` | read vs manage; 403 `ACCESS_DENIED` |
| `companyScopedUserReadsOwnCompanyOnly` | scope boundary |
| `listingAllCompaniesNeedsGlobalRead` | list rule |
| `branchManagerAtCompanyA_canCreateBranchesThereOnly` | manage + scope |
| `companyManagerCanUpdateOwnCompanyOnly` | PUT rule |
| `noPermissionsMeansNoAccess` | empty principal |
| `unknownOrganizationUrlsAreDenied_evenForAdmin` | fail-closed catch-all |

---

## `ActuatorSecurityIntegrationTest`
**Added in:** Step 4, File 12

| Test | Proves |
| --- | --- |
| `anonymousHealthIsStatusOnly` | no details for the public |
| `userWithoutThePermissionGetsStatusOnly` | logged in is not enough |
| `userWithHealthDetailsPermissionSeesTheDatabase` | the permission unlocks details |
| `livenessAndReadinessArePublic` | probes work for load balancers |
| `otherActuatorEndpointsDoNotExist_evenForAdmin` | `env`, `beans`, `heapdump`, `configprops` are 404 |

---

## `FirstAdminBootstrapTest`
**Added in:** Step 4, File 13 (unit test, Mockito, no DB)

| Test | Proves |
| --- | --- |
| `createsAMustChangeSystemAdmin_whenNoUsersAndConfigured` | normalised username, must-change, bcrypt, SYSTEM_ADMIN GLOBAL |
| `doesNothingWhenUsersExist` / `onlyWarnsWhenNoUsersAndNotConfigured` | safe no-ops |
| `halfConfiguredFailsStartup` / `weakPasswordFailsStartup_withoutRevealingIt` | fail fast, no secret in the message |
| `anotherInstanceCreatingItFirstIsNotAnError` | race between instances |
| `propertiesNeverPrintThePassword` | masked `toString()` |

Since Step 7 the bootstrap takes an `AuditLog`; the test passes a `RecordingAuditLog`. The audit map uses the known username and
`"SYSTEM_ADMIN"` rather than entity getters, because mocks return `null` and `Map.of` rejects nulls (regression).

---

## `ApiDocsDisabledIntegrationTest`, `ApiDocsEnabledIntegrationTest`
**Added in:** Step 5, File 3

| Test | Proves |
| --- | --- |
| `apiDocsAndSwaggerUiDoNotExistByDefault` | production default: 404 |
| `specDescribesOurEndpointsAndSessionAuth` | spec has our paths + cookie auth |
| `swaggerUiLoadsWithItsOwnCsp` / `apiResponsesKeepTheStrictCsp` | relaxed CSP only on docs paths |

---

## `IdentitySeedIntegrationTest`
Guards role → permission seeds across all migrations: SYSTEM_ADMIN has every permission, OWNER all but health details,
CASHIER read-only until POS, overrides only for supervisors.
---

## Step 7 test support: `TestSettings`, `SettingsTestSupport`, `RecordingAuditLog`
| Helper | Path | Use |
| --- | --- | --- |
| `TestSettings.defaults()` / `.with(Map<SettingKey, String>)` | `src/test/java/np/pharmaplus/shared/settings/` | unit tests that need `Settings` (no Spring) |
| `SettingsTestSupport` (`@Component`) | `src/test/java/np/pharmaplus/platform/internal/` | integration tests in **any** module: `set(key, value)`, `resetAll()` (also clears the cache) |
| `RecordingAuditLog` | `src/test/java/np/pharmaplus/shared/audit/` | unit tests: `events`, `actions()` |
| `OrganizationTestData` | `src/test/java/np/pharmaplus/support/` | create company / branch / location over the API as admin: `new OrganizationTestData(port, this::asAdmin)`. Codes `FXC-/FXB-/FXL-` + global counter, PANs from 800,000,001 (no collisions with other tests) |

`SettingsTestSupport` lives in test sources (never ships) and is picked up because test classes are on the scan path during tests.

---

## `SettingKeyTest`
**Added in:** Step 7, File 1 (unit)
Every key: default valid and in range, key fits the DB CHECK; keys unique; security floors can't be lowered; canonical form;
bad input reasons; corrupt stored value → default; lockout keys not client-visible; `intValue` refuses decimals.

## `SettingsServiceIntegrationTest`
**Added in:** Step 7, File 2
| Test | Proves |
| --- | --- |
| `defaultsApplyWhenNothingIsStored` | no rows → defaults, `changed=false`, `version=null` |
| `updateStoresTheCanonicalValueAndIsReadBack` | `"7.50"` stored as `"7.5"`, audit columns filled |
| `invalidValueIsRejectedWithReasonAndRange` | `INVALID_SETTING_VALUE` with `reason`, `min` |
| `staleOrMissingVersionIsAConflict` | optimistic locking, incl. "still thinks it's default" |
| `resetReturnsToTheDefault` | row deleted; reset at default is a no-op |
| `unknownKeyIsNotFound` | `UNKNOWN_SETTING` |
| `clientValuesNeverIncludeLockoutSettings` | client subset |
| `aCorruptStoredValueFallsBackToTheDefault` | hand-edited row can't break login |
| `everyRegisteredKeyIsAcceptedByTheDatabase` | **Regression:** the key CHECK once rejected every key |

## `SettingsHttpIntegrationTest`
**Added in:** Step 7, File 2b
Admin list; update then stale update → 409; out of range → 422 with details; unknown → 404 `UNKNOWN_SETTING`; reset over HTTP;
any signed-in user gets only client values; without the permission → 403; permission at company scope → 403 (GLOBAL required);
anonymous → 401; unknown URL → 403.

---

## `AuditEventTest`
**Added in:** Step 7, File 4a (unit)
Secret-looking keys refused (7 cases); null values kept; long reason cut to 500; oversized ids rejected; every action fits the column.

## `AuditLogIntegrationTest`
**Added in:** Step 7, File 4a
| Test | Proves |
| --- | --- |
| `writesTheEntryWithItsFields` | columns, JSON, `occurred_at` |
| `actorDefaultsToTheSignedInUser` | actor from the security context |
| `withoutAUserTheActorIsSystem` | `"system"`, `actor_id` null |
| `recordRollsBackWithTheCaller` | no entry for a rolled-back change |
| `recordIndependentlySurvivesTheCallersRollback` | kept even when the caller fails |
Append-only (`DENY UPDATE, DELETE`) is proven by `DatabaseSetupIntegrationTest`.

## `AuditTrailIntegrationTest`
**Added in:** Step 7, File 4b (end to end over HTTP)
| Test | Proves |
| --- | --- |
| `createUserWritesUserAndGrantWithOneCorrelationId` | `USER_CREATED` + `ROLE_GRANTED`, same correlation ID, actor, no password |
| `loginRecordsSuccessWithTheForwardedClientIp` | `LOGIN_SUCCEEDED`, `client_ip` = `X-Forwarded-For` (proves the forwarded-headers config) |
| `failedLoginIsKeptEvenThoughTheRequestFails` | `LOGIN_FAILED` survives the 401 |
| `unknownUsernameIsNotStored` | what was typed never reaches the log |
| `settingChangeRecordsBeforeAndAfter` | `SETTING_CHANGED` |
| `rejectedChangeLeavesNoEntry` | 422 → no row |

Override audit: `OverrideIntegrationTest` (approved actor = supervisor, rejected without the typed username, used exactly once).
Organization audit: `OrganizationIntegrationTest.companyUpdateIsAuditedWithBeforeAndAfter`.

## `AuditQueryIntegrationTest`
**Added in:** Step 7, File 4c
Filters by entity (newest first, before/after as objects); by action; paging with `hasMore`; date range; bad parameters → 400
(size 500, unknown action, bad date, reversed range → `VALIDATION_FAILED`), never 500; only GLOBAL `platform.audit.read`
(none / company scope → 403, anonymous → 401, unknown URL → 403).

---

## `BsCalendarTableTest`
**Added in:** Step 7, File 5a (unit)
Anchor dates both ways (New Years 2080–2082, FY starts 2081/2082, the last day of FY 2081/82 = 2082-03-32, the day the file was
written); every day 2023-04-14 … 2027-04-13 round-trips; fiscal-year labels and boundary; `lastDayOf`; impossible day →
`INVALID_BS_DATE`; outside the data → `BS_DATE_OUT_OF_RANGE`; broken data (late start, month 33, gap) fails construction.

## `CalendarReadinessServiceTest`
**Added in:** Step 7, File 5b (unit, fixed clock)
Next year missing 30 days before New Year → CRITICAL; 31 days → OK; next year unconfirmed inside the window → REVIEW_NEEDED;
current year unconfirmed → REVIEW_NEEDED all year; window from settings; today outside the data → CRITICAL;
**00:15 Nepal time is already the new BS day** (UTC is still the previous day).

## `CalendarHttpIntegrationTest`
**Added in:** Step 7, File 5b
The seeded table loads and every day 2070–2090 round-trips; `/today` = the Nepal date; conversions with the fiscal year;
422 `INVALID_BS_DATE` / `BS_DATE_OUT_OF_RANGE`, 400 for malformed dates; month lengths; readiness and years admin-only;
confirm → `OFFICIAL`, audited, calendar reloaded, stale version → 409. Restores year 2070 in `@AfterEach`.


## `NumberPatternTest`, `DocumentNumbersIntegrationTest` (Step 7, File 6b)
Patterns: rendering with both FY tokens; 12 invalid patterns with their reasons; sequence must fit the width.
Numbering: starts at 1 per fiscal year (incl. the FY boundary 2082-03-32 / 2083-04-01); rollback returns the number;
branch beats company; per-type series and `SERIES_NOT_CONFIGURED`; exhausted series doesn't move the counter;
outside a transaction → `IllegalTransactionStateException`; impossible date; **200 parallel postings → exactly 1..200**;
app login can't delete series/counters; every `DocType` passes the DB CHECK.

## `DocSeriesHttpIntegrationTest` (Step 7, File 6c)
Create → 201 + Location, list shows `nextNumber` for today's fiscal year; branch series with name; another company's branch → 404;
duplicate → 409; pattern without fiscal year → 422 `FISCAL_YEAR_COUNT`; unknown type → 400; change allowed until the first
number, then 409 `SERIES_IN_USE`; stale version → 409; audited; access by the company in the URL (own 200, other 403, none 403,
anonymous 401, unknown URL 403, non-numeric id 400).

testing.md: "Need a real user (password, role, scope) from another module's test? new IdentityTestUsers(applicationContext).create(prefix, roleCode, scope)."