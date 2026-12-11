# PharmaPlus Code Guide

What each source file does, the rules it guarantees, and what to check before
changing it. Written alongside the code, one section per file.

- Architecture and diagrams: [../architecture/PharmaPlus_Architecture.md](../architecture/PharmaPlus_Architecture.md)
- Run instructions: [../../README.md](../../README.md)

## How to use this guide
- **Read [standards.md](standards.md) first.** Every file follows it.
- **Deferred something? Add it to [follow-ups.md](follow-ups.md)** with an owner step, in the same commit.
- **Before changing a file**, read its section, especially *Before you change it*.
- **When you add a file**, add a section using the template below, in the same commit.
- **When you change a rule**, update the section in the same commit as the code.
- **Every file we build comes with its docs edits** (module doc section, this index, `testing.md`, `follow-ups.md`, and an ADR
  when a decision is made). They go in the same commit as the code; a file isn't done until its docs are.

## Where files go
| Kind | Folder | Can use test libraries? |
| --- | --- | --- |
| Production code | `backend/src/main/java/np/pharmaplus/...` | No |
| Config, migrations | `backend/src/main/resources/...` | n/a |
| Tests | `backend/src/test/java/np/pharmaplus/...` (same package as the class tested) | Yes |

A test in `src/main/java` fails to compile with "package org.junit.jupiter.api does not exist",
because test-scoped dependencies (`<scope>test</scope>` in `pom.xml`) are only visible to `src/test/java`.
## Index
| Module | Doc | Files covered |
| --- | --- | --- |
| Shared kernel | [shared-kernel.md](shared-kernel.md) | `Money`, `Qty`, `MoneyConverter`, `QtyConverter`, `BaseEntity`, `TimeConfig`, `JpaAuditingConfig`, `ErrorCode`, `CommonErrors`, `BusinessException`, `GlobalExceptionHandler`, `Text`, `OpenApiConfig`; Step 7 contracts: `shared.settings` (`SettingKey`, `Settings`, `InvalidSettingValueException`), `shared.audit` (`AuditLog`, `AuditEvent`, `AuditAction`), `shared.calendar` (`BsDate`, `FiscalYear`, `BsCalendar`, `BsCalendarTable`, `CalendarStatus`, `CalendarErrors`), shared.numbering (DocType, DocumentNumbers, DocumentNumber, NumberPattern, NumberingErrors)|
| Platform | [platform.md](platform.md) | `V008__app_setting.sql`, `V009__platform_settings_permission.sql`, `V010__platform_audit_read.sql`, `V011__bs_calendar.sql`, `PlatformErrors`, `SettingDtos`, `AuditDtos`, `CalendarDtos`, `AppSetting`, `AppSettingRepository`, `SettingsService`, `SettingsController`, `PlatformAccessRules`, `JdbcAuditLog`, `AuditQueryService`, `AuditController`, `JdbcBsCalendar`, `CalendarReadinessService`, `CalendarAdminService`, `BsCalendarYear`, `BsCalendarYearRepository`, `CalendarController`, `PlatformSchedulingConfig`, V012, V013, JdbcDocumentNumbers |
| Organization | [organization.md](organization.md) | `V002__organization.sql`, `LocationType`, `Company`, `Branch`, `Location`, repositories, `OrganizationLimits`, DTOs, `OrganizationErrors`, `OrganizationMapper`, `OrganizationService`, `OrganizationController`, `OrganizationAccessRules`, `JdbcOrganizationHierarchy`, `OrganizationIntegrationTest`, `TextTest` |
| Identity | [identity.md](identity.md) | `V003__spring_session.sql`, `V004__identity.sql`, `V005__app_user_password_hash_check.sql`, `IdentityLimits`, `AccessScope`, `Permission`, `Role`, `AppUser`, `UserRoleScope`, repositories, `PasswordConfig`, `PharmaUserPrincipal`, `IdentityUserDetailsService`, `SecurityConfig`, `SessionPolicyProperties`, `AbsoluteSessionTimeoutFilter`, `AuthenticationConfig`, `AuthController`, `AuthDtos`, `IdentityErrors`, `LoginAttemptService`, `PasswordPolicy`, `PasswordService`, `UserSessions`, `ProblemSecurityHandlers`, `HttpAuthorizationRules`, `ScopeTarget`, `ScopeAccess`, `OrganizationHierarchy`, `BootstrapAdminProperties`, `FirstAdminBootstrap`, `V006__pos_roles_and_override.sql`, `V007__override_approval.sql`, `UserAdminService`, `UserAdminController`, `IdentityAccessRules`, `UserDtos`, `OverrideService`, `OverrideController`, `OverrideApprovals`, `OverrideDtos`, `OverrideAction`, `PasswordChangeRequiredFilter`, `ProblemSecurityHandlers` (Step 7: `LoginPolicyProperties` and `PasswordPolicyProperties` removed; see identity.md "Step 7 changes") |
| Testing | [testing.md](testing.md) | `AbstractIntegrationTest` (incl. `asAdmin`), `DatabaseSetupIntegrationTest`, `ErrorHandlingIntegrationTest`, `SchemaGuardIntegrationTest`, `PasswordConfigTest`, `IdentityUserDetailsServiceIntegrationTest`, `AbsoluteSessionTimeoutFilterTest`, `SecurityConfigIntegrationTest`, `AuthIntegrationTest`, `PasswordPolicyTest`, `PasswordChangeIntegrationTest`, `JpaAuditingConfigTest`, `AuditingIntegrationTest`, `ScopeAccessTest`, `OrganizationAccessIntegrationTest`, `ActuatorSecurityIntegrationTest`, `FirstAdminBootstrapTest`, `ApiDocsDisabledIntegrationTest`, `ApiDocsEnabledIntegrationTest`, `IdentitySeedIntegrationTest`, `UserAdminRead/Write/ActionsIntegrationTest`, `OverrideIntegrationTest`; Step 7: `SettingKeyTest`, `SettingsServiceIntegrationTest`, `SettingsHttpIntegrationTest`, `AuditEventTest`, `AuditLogIntegrationTest`, `AuditTrailIntegrationTest`, `AuditQueryIntegrationTest`, `BsCalendarTableTest`, `CalendarReadinessServiceTest`, `CalendarHttpIntegrationTest`, helpers `TestSettings`, `SettingsTestSupport`, `RecordingAuditLog`, NumberPatternTest, DocumentNumbersIntegrationTest |
| Standards | [standards.md](standards.md) | (rules for every file) |
| Follow-ups | [follow-ups.md](follow-ups.md) | open decisions, deferred work, business questions |
| Frontend | [frontend.md](frontend.md) | `vite.config.ts` (dev proxy), `App.tsx` (temporary), `index.css`, `theme.ts`, `AppProviders`, `i18n/` (`en.ts`, `index.ts`, `i18next.d.ts`), `api/` (`schema.d.ts`, `client.ts`, `csrf.ts`, `errors.ts`), `auth/` (`useAuth`, `permissions`, `AuthEvents`), `queryClient.ts`, `LoginPage`,, `ChangePasswordPage`, `passwordPolicy.ts`, `errorMessage.ts`, `test/` helpers, `pages/`, `organization/` (screens, forms, `orgApi`), `components/`, `users/` (Step 6, File 7) |
| CI & dependencies | [ci.md](ci.md) | `.github/workflows/ci.yml`, `.github/dependabot.yml`, `.gitattributes`, branch ruleset |
| Deployment | [deployment.md](deployment.md) | Dockerfiles, Nginx config + security headers + forwarded headers, `deploy/docker-compose.yml`, `.env.example`, log lines to watch, upgrade notes |

## Decisions and open questions
| Doc | What |
| --- | --- |
| [ADR-011](../adr/ADR-011-browser-sessions.md) | browser sessions |
| [ADR-012](../adr/ADR-012-deployment-and-customer-isolation.md) | deployment, one installation per customer |
| [ADR-013](../adr/ADR-013-configurable-product.md) | rules in code, values in settings (amended by ADR-018) |
| [ADR-014](../adr/ADR-014-compliance-core-and-versioning.md) | compliance core and versioning |
| [ADR-015](../adr/ADR-015-tax-registration-and-invoice-types.md) | tax registration and invoice types |
| [ADR-016](../adr/ADR-016-retail-pos.md) | retail POS |
| [ADR-017](../adr/ADR-017-user-administration.md) | user administration |
| [ADR-018](../adr/ADR-018-platform-services.md) | settings, audit log, BS calendar |
| [notes/questions-for-ramesh-sir.md](../notes/questions-for-ramesh-sir.md) | open questions for Ramesh sir (Q-CAL-1…4) |

## Section template
Copy this for each new file:

    ## `ClassName`
    **Path:** `backend/src/main/java/...`
    **Added in:** Step N

    ### What it does
    One or two sentences.

    ### Used by
    Which modules or classes depend on it.

    ### Rules it guarantees
    The invariants this file enforces. If any of these break, something downstream is wrong.

    ### Before you change it
    - [ ] Checklist of things to verify or decide before editing.

    ### Tests
    Which test classes cover it, and how to run them.

    ### Decisions and open questions
    Why it's built this way; links to ADRs or questionnaire items.

## Troubleshoot
| Symptom | Cause | Fix |
| --- | --- | --- |
| `/actuator/health` shows only `{"status":"UP"}` locally | Intended since Step 4, File 12 | Log in as a user with `system.health.details` (e.g. `local.admin`) and call it with your session cookie |
| Every integration test fails with "Failed to load ApplicationContext" | the app can't start; usually a migration failed | `grep -h -m3 "Caused by" target/surefire-reports/*.txt`, then `grep -h -m1 "Message" -A1 target/surefire-reports/*.txt` |
| `@Autowired` fields are `null` in a new integration test | the class lacks `@SpringBootTest(webEnvironment = RANDOM_PORT)` | copy the annotation from another integration test |
| A test passes alone but fails in the full run | a setting or calendar change leaked from another test class | restore global state in `@AfterEach` (testing.md) |
| `git status` shows `backend/target/...` | build output tracked | `git rm -r --cached backend/target`; it's in `.gitignore` |
| More platform issues | | see [platform.md → Troubleshoot](platform.md#troubleshoot) |


- **Text blocks strip trailing spaces.** Never end a text block with `WHERE ` / `AND ` and concatenate after it —
  the space vanishes (`WHEREt.x`). Put the joining space in a normal string: `""" + " " + side`.
