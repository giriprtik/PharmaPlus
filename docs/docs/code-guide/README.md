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
| Shared kernel | [shared-kernel.md](shared-kernel.md) | `Money`, `Qty`, `MoneyConverter`, `QtyConverter`, `BaseEntity`, `TimeConfig`, `JpaAuditingConfig`, `ErrorCode`, `CommonErrors`, `BusinessException`, `GlobalExceptionHandler`, `Text` |
| Organization | [organization.md](organization.md) | `V002__organization.sql`, `LocationType`, `Company`, `Branch`, `Location`, repositories, `OrganizationLimits`, DTOs, `OrganizationErrors`, `OrganizationMapper`, `OrganizationService`, `OrganizationController`, `OrganizationAccessRules`, `JdbcOrganizationHierarchy`, `OrganizationIntegrationTest`, `TextTest` |
| Identity | [identity.md](identity.md) | `V003__spring_session.sql`, `V004__identity.sql`, `V005__app_user_password_hash_check.sql`, `IdentityLimits`, `AccessScope`, `Permission`, `Role`, `AppUser`, `UserRoleScope`, repositories, `PasswordConfig`, `PharmaUserPrincipal`, `IdentityUserDetailsService`, `SecurityConfig`, `SessionPolicyProperties`, `AbsoluteSessionTimeoutFilter`, `AuthenticationConfig`, `AuthController`, `AuthDtos`, `IdentityErrors`, `LoginPolicyProperties`, `LoginAttemptService`, `PasswordPolicyProperties`, `PasswordPolicy`, `PasswordService`, `UserSessions`, `ProblemSecurityHandlers`, `HttpAuthorizationRules`, `ScopeTarget`, `ScopeAccess`, `OrganizationHierarchy`, `BootstrapAdminProperties`, `FirstAdminBootstrap`, `V006__pos_roles_and_override.sql`|
| Testing | [testing.md](testing.md) | `AbstractIntegrationTest` (incl. `asAdmin`), `DatabaseSetupIntegrationTest`, `ErrorHandlingIntegrationTest`, `SchemaGuardIntegrationTest`, `PasswordConfigTest`, `IdentityUserDetailsServiceIntegrationTest`, `AbsoluteSessionTimeoutFilterTest`, `SecurityConfigIntegrationTest`, `AuthIntegrationTest`, `PasswordPolicyTest`, `PasswordChangeIntegrationTest`, `JpaAuditingConfigTest`, `AuditingIntegrationTest`, `ScopeAccessTest`, `OrganizationAccessIntegrationTest`, `ActuatorSecurityIntegrationTest`, `FirstAdminBootstrapTest`, `ApiDocsDisabledIntegrationTest`, `ApiDocsEnabledIntegrationTest`, `IdentitySeedIntegrationTest`|
| Standards | [standards.md](standards.md) | (rules for every file) |
| Follow-ups | [follow-ups.md](follow-ups.md) | open decisions, deferred work, business questions |
| Frontend | [frontend.md](frontend.md) | `vite.config.ts` (dev proxy), `App.tsx` (temporary), `index.css`, `theme.ts`, `AppProviders`, `i18n/` (`en.ts`, `index.ts`, `i18next.d.ts`), `api/` (`schema.d.ts`, `client.ts`, `csrf.ts`, `errors.ts`), `auth/` (`useAuth`, `permissions`, `AuthEvents`), `queryClient.ts`, `LoginPage`,, `ChangePasswordPage`, `passwordPolicy.ts`, `errorMessage.ts`, `test/` helpers, `pages/`, `organization/` (screens, forms, `orgApi`), `components/`|
| CI & dependencies | [ci.md](ci.md) | `.github/workflows/ci.yml`, `.github/dependabot.yml`, `.gitattributes`, branch ruleset |
| Deployment | [deployment.md](deployment.md) | Dockerfiles, Nginx config + security headers, `deploy/docker-compose.yml`, `.env.example` |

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
| `/actuator/health` shows only `{"status":"UP"}` locally | Intended since Step 4, File 12 | Log in as a user with `system.health.details` (e.g. `local.admin`) and call it with your session cookie |
