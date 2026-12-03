# Identity module

Users, roles, permissions, scopes, login and sessions. Package: `np.pharmaplus.identity`.
Decision record: [ADR-011 Browser sessions](../adr/ADR-011-browser-sessions.md).

---
> **How a request is secured (read this first)**
> `SessionRepositoryFilter` (load session from SQL Server) → `SecurityContextHolderFilter` → `AbsoluteSessionTimeoutFilter`
> → `CsrfFilter` (writes) → `AuthorizationFilter` (public paths, then each module's `HttpAuthorizationRules`, then "logged in")
> → `PasswordChangeRequiredFilter` → controller. Any rejection → `ProblemSecurityHandlers` → `GlobalExceptionHandler` (problem JSON).
> Login: `AuthController` → `AuthenticationManager` (`IdentityUserDetailsService` + bcrypt) → session ID + CSRF rotation → `LoginAttemptService`.

## `V003__spring_session.sql`
**Path:** `backend/src/main/resources/db/migration/V003__spring_session.sql`
**Added in:** Step 4

### What it does
Creates `SPRING_SESSION` and `SPRING_SESSION_ATTRIBUTES`, Spring Session JDBC's own SQL Server schema.
Sessions live in the database: they survive restarts and can be revoked per user (`PRINCIPAL_NAME`).

### Rules
- **Framework-owned:** exact copy of Spring Session's schema. Excluded from `SchemaGuardIntegrationTest`
  (`FRAMEWORK_TABLES_SQL`). Its `ON DELETE CASCADE` is required by Spring Session.
- Flyway creates it; `spring.session.jdbc.initialize-schema: never`.
- Never store business data in session attributes beyond the security context.

### Before you change it
- [ ] **Spring Session upgrades** may change this schema. Check its release notes and write a new migration;
      never edit this one.

---

## `SecurityConfig`
**Path:** `backend/src/main/java/np/pharmaplus/identity/internal/SecurityConfig.java`
**Added in:** Step 4 (temporary in File 1, real in File 5)

### Rules
| Rule | How |
| --- | --- |
| Deny by default | Public: `GET /actuator/health/**`, `/error`, `GET /api/v1/auth/csrf`, `POST /api/v1/auth/login`. Everything else needs a session; permissions per endpoint (File 10) |
| CSRF | `csrf.spa()`: readable `XSRF-TOKEN` cookie, sent back as the `X-XSRF-TOKEN` header on writes |
| No session for anonymous | `NullRequestCache`, otherwise every 401 writes a session row |
| Not logged in | 401 (`HttpStatusEntryPoint`); problem JSON in File 8 |
| Headers | defaults (nosniff, frame DENY, no-store, HSTS on https) + CSP `default-src 'none'` + `Referrer-Policy: no-referrer` |
| Session fixation | `changeSessionId`, applied explicitly by the login endpoint (File 6) |

### Configuration (`application.yml`)
| Key | Default | Meaning |
| --- | --- | --- |
| `pharmaplus.security.session-idle-timeout` | `10m` | **fallback only** (sessions before sign-in). Every signed-in session gets its idle timeout from the admin setting `security.session.idle-timeout-minutes` at login (Step 7, File 3) |
| `pharmaplus.security.session-max-age` | `24h` | absolute limit after login; `0` = unlimited |
| `pharmaplus.security.cookie-secure` | `true` | `false` only in local yml |
| `server.servlet.session.cookie.*` | `PP_SESSION`, HttpOnly, SameSite=Strict | session cookie flags |

### Actuator (Step 4, File 12)
| Key | Value | Why |
| --- | --- | --- |
| `management.endpoints.web.exposure.include` | `health` | nothing else exists over HTTP |
| `management.endpoint.health.show-details` | `when-authorized` | details only for `system.health.details` |
| `management.endpoint.health.roles` | `system.health.details` | matched against permission authorities |
| `management.endpoint.health.probes.enabled` | `true` | public `/liveness`, `/readiness` (status only) |
Never expose `env`, `heapdump`, `configprops` or `loggers`.

### Before you change it
- [ ] A new public path is a security decision: add it to the table above and give it a test.
- [ ] Never disable CSRF for browser endpoints. API clients (F21) get a separate chain.
- [ ] SPA and API stay on one origin; no CORS.

---

## `SessionPolicyProperties`
**Path:** `backend/src/main/java/np/pharmaplus/identity/internal/SessionPolicyProperties.java`
Binds `pharmaplus.security.session-max-age` (default 24 h, must be ≥ 0, 0 = unlimited). Moves to the settings module in Step 5 (F20).

---

## `AbsoluteSessionTimeoutFilter`
**Path:** `backend/src/main/java/np/pharmaplus/identity/internal/AbsoluteSessionTimeoutFilter.java`
Ends a session `session-max-age` after login, even if the user is active. The login time is stored in the session attribute
`pp.authenticatedAt` (stamped at login, or on the first authenticated request if missing). An expired session is invalidated
(row deleted, cookie expired) and the request continues as anonymous, so the user gets a 401.

**Before you change it:** never make it a `@Component`; never call `getSession(true)` in it.
---

## `V004__identity.sql`
**Path:** `backend/src/main/resources/db/migration/V004__identity.sql`
**Added in:** Step 4

### Model
```mermaid
erDiagram
    app_user ||--o{ user_role_scope : "is granted"
    role ||--o{ user_role_scope : "granted as"
    role ||--o{ role_permission : bundles
    permission ||--o{ role_permission : "included in"
    company |o--o{ user_role_scope : "scope (optional)"
    branch |o--o{ user_role_scope : "scope (optional)"
    location |o--o{ user_role_scope : "scope (optional)"
```

### Rules the database enforces
| Rule | Constraint |
| --- | --- |
| Username unique, lower-case `a-z 0-9 . _ -`, ≥ 3 chars | `uq_app_user_username`, `ck_app_user_username` |
| Only a password **hash** is stored | `password_hash` (format checked by the app) |
| Permission codes lower-case dotted | `ck_permission_code` |
| Role codes follow the business-code rule | `ck_role_code` |
| A grant has at most one scope (none = GLOBAL) | `ck_user_role_scope_single_scope` |
| Revoked grants record who revoked them | `ck_user_role_scope_revocation` |
| No duplicate **active** grant | `uq_user_role_scope_active` (filtered on `revoked_at IS NULL`) |
| Users, roles, permissions, grants never deleted | `DENY DELETE ... TO pp_runtime` |

### Seeded data
| Role | Permissions |
| --- | --- |
| `SYSTEM_ADMIN` | all |
| `OWNER` | all except `system.health.details` |
| `BRANCH_MANAGER` | `organization.read`, `organization.location.manage`, `identity.user.read` |
| `STAFF` | `organization.read` |

### Before you change it
- [ ] **New permission** = a new migration inserting it **and** the code that checks it, in the same commit.
      Permission codes are a contract between code and data.
- [ ] **Never put users or passwords in a migration.** The first admin comes from environment variables (File 12).
- [ ] **Revoke, don't delete:** set `revoked_at` / `revoked_by`.
- [ ] **New scope level** (e.g. department) = new nullable FK column + update the single-scope CHECK + filtered index.
- [ ] Code checks **permissions** (`organization.branch.manage`), never role names.

### Decisions and open questions
- Real FK columns per scope level instead of `scope_type` + `scope_id` (which can't have a foreign key).
- Revocation keeps history for audits ("who had access when").
- Final role list depends on the discovery interviews: follow-up Q13.

---

## `IdentityLimits`
**Path:** `backend/src/main/java/np/pharmaplus/identity/api/IdentityLimits.java`
**Added in:** Step 4

Single source for identity field lengths (username, display name, email, password hash, role and
permission codes). Must match V004; used by entities, DTOs and the schema guard.

**Before you change it:** a limit change = this constant + a migration, same commit.

---

## `Permission`
**Path:** `backend/src/main/java/np/pharmaplus/identity/internal/Permission.java`
**Added in:** Step 4

Read-only entity for the permission catalog. `@Immutable` (Hibernate never updates it) and no public
constructor: permissions exist only through migrations, together with the code that checks them.

**Before you change it:** never add a public constructor or setters. A new permission is a migration.

---

## `Role`
**Path:** `backend/src/main/java/np/pharmaplus/identity/internal/Role.java`
**Added in:** Step 4

### What it does
A named permission bundle. Owns its permissions through `@ManyToMany` on the `role_permission` link table.

### Rules it guarantees
- `code` and `is_system` are immutable.
- `permissionCodes()` returns an unmodifiable `Set<String>`; callers can't alter the role through it.
- Permissions are `LAZY` and held in a `Set` (no duplicates, no `MultipleBagFetchException`).

### Before you change it
- [ ] **The `@ManyToMany` is a justified exception** to the no-collections rule (a role owns its permissions).
      Don't copy the pattern elsewhere without the same justification.
- [ ] **System roles' permissions change only by migration.** When custom-role editing arrives, its methods
      must refuse to modify `isSystem()` roles.
- [ ] Access `permissionCodes()` only inside a transaction.

---

## `PasswordConfig`
**Path:** `backend/src/main/java/np/pharmaplus/identity/internal/PasswordConfig.java`
**Added in:** Step 4

`DelegatingPasswordEncoder` with bcrypt, cost 12. Hashes are prefixed with the algorithm (`{bcrypt}...`),
so a stronger algorithm can be added later and old hashes keep working.

**Before you change it:**
- [ ] Never lower the cost. Raising it costs login CPU; measure first.
- [ ] Adding an algorithm (e.g. `{argon2}`): add it to the map, make it the default id; old `{bcrypt}` hashes still verify.
- [ ] bcrypt ignores bytes after the 72nd: the password policy must cap passwords at 72 **bytes** (UTF-8).

---

## `PharmaUserPrincipal`
**Path:** `backend/src/main/java/np/pharmaplus/identity/api/PharmaUserPrincipal.java`
**Added in:** Step 4

### What it does
The logged-in user for the whole session: id, username, status, **authorities = permission codes**, and
**scopes per permission** (`scopesFor("organization.read")`).

### Rules it guarantees
- Immutable (except the hash, erased right after login: `eraseCredentials()`).
- Serializable: it is stored in `SPRING_SESSION_ATTRIBUTES`.
- `toString()` never contains the hash; equality is by username.

### Before you change it
- [ ] **Every new field must be `Serializable` and small.** Never put entities in it.
- [ ] **Incompatible changes break stored sessions:** clear `SPRING_SESSION` on that deployment (runbook F51).
      Keep `serialVersionUID = 1L` for compatible additions.
- [ ] Code checks **permissions** (`hasAuthority('organization.read')`), never role names.

---

## `IdentityUserDetailsService`
**Path:** `backend/src/main/java/np/pharmaplus/identity/internal/IdentityUserDetailsService.java`
**Added in:** Step 4

Loads a user for login: normalises the username (`AppUser.normalizeUsername`), loads the user and all active
grants + roles + permissions (one `join fetch`), and merges them into permission → scopes.
Unknown and malformed usernames both throw `UsernameNotFoundException("User not found")`; Spring turns that into
the same "bad credentials" as a wrong password, with the same timing.

**Before you change it:** keep it to two queries; never reveal why a username wasn't found.

---

## `AuthController` (`/api/v1/auth`)
**Path:** `backend/src/main/java/np/pharmaplus/identity/internal/AuthController.java`
**Added in:** Step 4, File 6

| Endpoint | Access | Result |
| --- | --- | --- |
| `GET /csrf` | public | 204 + `XSRF-TOKEN` cookie |
| `POST /login` | public + CSRF | 200 `CurrentUser`, or 401 `INVALID_CREDENTIALS` for **every** failure |
| `GET /me` | session | 200 `CurrentUser` |
| `POST /password` | session + CSRF (allowed while must-change) | 200 `CurrentUser`; ends other sessions; rotates session ID; 422 `CURRENT_PASSWORD_INCORRECT` / `PASSWORD_POLICY_VIOLATION` |
| `POST /logout` | session + CSRF | 204; session row deleted, cookies cleared |

**Login order (don't reorder):** authenticate → rotate session ID + CSRF token → save context → set this session's idle timeout from
the setting (fixed for the session's life: an admin's later change applies at the next sign-in) → stamp `pp.authenticatedAt` → write new CSRF cookie.

**Audit (Step 7):** `LOGIN_SUCCEEDED` / `LOGIN_FAILED` come from `LoginAttemptService`; `logout` writes `LOGOUT` before ending the session.

**SPA flow:** `GET /csrf` → read `XSRF-TOKEN` cookie → `POST /login` with header `X-XSRF-TOKEN` → re-read cookie (rotated) → after logout, `GET /csrf` again.

### Before you change it
- [ ] Never return different messages, codes or statuses for different login failures.
- [ ] Any DTO carrying a secret overrides `toString()`.
- [ ] Logout stays POST + CSRF (a GET logout can be triggered by any image tag).
- [ ] An unreadable stored hash (missing or unknown `{id}`) returns the generic 401 and logs an ERROR naming the user; never a 500.

---

## `AuthenticationConfig`
**Path:** `backend/src/main/java/np/pharmaplus/identity/internal/AuthenticationConfig.java`
- `AuthenticationManager`: `DaoAuthenticationProvider` with our user service and encoder. **Account status is checked after the password** (no timing leak). `ProviderManager` erases the hash after success.
- `SecurityContextRepository`: request attribute + HTTP session; the same bean is used by `SecurityConfig` and login.
- `CsrfTokenRepository`: must match `csrf.spa()` defaults (`XSRF-TOKEN`, readable).
- `SessionAuthenticationStrategy`: change session ID + rotate CSRF token.

---

## `AuthDtos`, `IdentityErrors`
**Paths:** `backend/src/main/java/np/pharmaplus/identity/api/`
`LoginRequest` (username ≤ 50, password ≤ 128 chars, `toString()` masks the password); `CurrentUser` (id, username, display name,
`mustChangePassword`, permissions → scopes). `IdentityErrors.INVALID_CREDENTIALS` → 401.

---

## `V005__app_user_password_hash_check.sql`
**Added in:** Step 4, File 6
`ck_app_user_password_hash_prefix`: `password_hash LIKE '{%}_%'`. Every hash must name its algorithm, even when written by raw SQL.
Before applying it to an environment with existing users, check that no row lacks the prefix (otherwise the migration fails by design).

---

## Lockout: `LoginAttemptService`, `AppUserRepository` updates
**Added in:** Step 4, File 7 (values from settings since Step 7, File 3; `LoginPolicyProperties` removed)

| Situation | Effect |
| --- | --- |
| Wrong password, active, not locked | count + 1; at `security.lockout.max-attempts` (default 5) → locked `security.lockout.duration-minutes` (default 15), count reset |
| Wrong password while locked / unknown / inactive user | nothing written |
| Right password while locked | generic 401 (status checked after the password) |
| Success | count 0, lock cleared, `last_login_at` set |

Counting is one atomic `UPDATE` (parallel attempts are never lost) that bumps `version` (concurrent admin edits get 409).
`LoginAttemptService` methods run in their own transactions. Only `BadCredentialsException` counts as a failure.
Values: admin settings `security.lockout.max-attempts` (3–10) and `security.lockout.duration-minutes` (5–1440), read on every failure
and passed into the same atomic SQL. Lowering the attempts applies to the next failure (the SQL compares `>=`).
Audit: `LOGIN_FAILED` (entity = the user when the username exists; unknown usernames are never stored) and `LOGIN_SUCCEEDED`,
written inside these `REQUIRES_NEW` transactions. `ACCOUNT_LOCKED` is not emitted yet (F68).

### Before you change it
- [ ] `LoginAttemptService` is `REQUIRES_NEW`: failures are saved even when the caller rolls back. Keep it that way.
- [ ] Changing the rules: update the SQL **and** `AppUser.recordFailedLogin` (tests use it).
- [ ] Keep the failure response identical for locked accounts.

---

## Passwords: `PasswordPolicy`, `PasswordService`, `UserSessions`, `PasswordChangeRequiredFilter`
**Added in:** Step 4, File 8 (minimum from settings since Step 7, File 3; `PasswordPolicyProperties` removed)

### Policy (new passwords)
| Rule | Code |
| --- | --- |
| at least `security.password.min-length` characters (setting: default 10, allowed 10–64; read once per check, so the rule and the error's `minLength` always agree) | `TOO_SHORT` |
| at most 72 **bytes** UTF-8 (bcrypt) | `TOO_LONG` |
| must not contain the username (exact match only for usernames under 4 chars) | `CONTAINS_USERNAME` |
| must differ from the current password | `SAME_AS_CURRENT` |
No complexity rules, no expiry (NIST SP 800-63B). Login rejects >72-byte passwords before bcrypt (generic 401, counted).
Raising the minimum applies to **new** passwords only; existing users aren't forced to change (F66).
`PasswordService` audits `PASSWORD_CHANGED` (voluntary and forced changes).

### Change password (`POST /api/v1/auth/password`)
Order: verify current (wrong → counted, 422) → policy → save → end OTHER sessions → rotate this session ID → reload the principal.

### Must-change gate
`PasswordChangeRequiredFilter` (after authorization): while `mustChangePassword`, everything except
`GET /auth/me`, `GET /auth/csrf`, `POST /auth/password`, `POST /auth/logout` → 403 `PASSWORD_CHANGE_REQUIRED`.

### `UserSessions`
`endOtherSessions(username, keepId)`, `endAllSessions(username)` via Spring Session's principal-name index.

### Before you change it
- [ ] New secret-carrying DTOs mask `toString()`.
- [ ] Don't add to the gate's allow-list without a test.
- [ ] Never rotate the session ID before ending other sessions.

---

## Module authorization: `HttpAuthorizationRules`, `ScopeTarget`, `ScopeAccess`, `OrganizationHierarchy`
**Paths:** `backend/src/main/java/np/pharmaplus/identity/api/`
**Added in:** Step 4, File 11

Each module provides an `HttpAuthorizationRules` bean (its URLs → permission + scope rule, ending in `denyAll()` for its prefix).
`SecurityConfig` applies them all before `anyRequest().authenticated()`.

`ScopeAccess.covers(scopes, target, mode, hierarchy)`:
| Scope | MANAGE covers | READ also covers |
| --- | --- | --- |
| GLOBAL | everything | |
| COMPANY c | c and everything in it | |
| BRANCH b | b and its locations | b's company |
| LOCATION l | l only | l's branch and company |

---

## First-admin bootstrap: `FirstAdminBootstrap`, `BootstrapAdminProperties`
**Added in:** Step 4, File 13

On startup, if `app_user` is empty and `PP_BOOTSTRAP_ADMIN_USERNAME` + `PP_BOOTSTRAP_ADMIN_PASSWORD` are set: creates that user as
SYSTEM_ADMIN (GLOBAL) with **must change password**. Optional `PP_BOOTSTRAP_ADMIN_DISPLAY_NAME` (default "System Administrator").

| Situation | Result |
| --- | --- |
| no users, configured | admin created (INFO, no password logged) |
| no users, not configured | WARN with instructions |
| only one variable set / bad username / weak password | **startup fails** with a clear message |
| users exist | nothing; WARN if variables still set |
| two instances race | one creates, the other logs INFO |

### Before you change it
- [ ] Never log or print the password (`toString()` masked; errors list rule names only).
- [ ] The bootstrap must only ever run on an empty `app_user` table.

---

## Seeded roles and permissions (V004 + V006 + V009 + V010)
| Role | Permissions |
| --- | --- |
| SYSTEM_ADMIN | **all** (guarded by `IdentitySeedIntegrationTest`) |
| OWNER | all except `system.health.details` (incl. `platform.settings.manage`, `platform.audit.read`) |
| BRANCH_MANAGER | `organization.read`, `organization.location.manage`, `identity.user.read`, `sales.override` |
| STAFF | `organization.read` |
| CASHIER | `organization.read` (sales permissions with the POS, Step 11) |

### Before you change it
- [ ] New permission = new migration that also grants it to SYSTEM_ADMIN (and OWNER unless excluded); the seed test fails otherwise.
- [ ] Never edit an applied migration.
- [ ] User-admin authorization rules: ADR-017.

---

## User administration, read side (Step 6, File 3): `UserAdminService`, `UserAdminController`, `IdentityAccessRules`
`GET /api/v1/users` (visible users), `GET /api/v1/users/{id}` (user + active grants; 404 if not visible).
Visibility = ADR-017 R1: GLOBAL `identity.user.read` sees all; otherwise a user is visible if any active grant lies inside
one of the reader's scopes (`ScopeAccess` MANAGE mode via `OrganizationHierarchy.targetOf`). Other `/api/v1/users/**`
are denied until their rules exist.

---

## User administration, writes (Step 6, File 4)
| Endpoint | Rules |
| --- | --- |
| `POST /api/v1/users` | R2 (non-global admin must add a grant inside their scope), R3 per grant, policy-checked temporary password, must change |
| `POST /api/v1/users/{id}/grants` | target visible to my manage scope; R3; no duplicates; ends target's sessions (R8) |
| `POST /api/v1/users/{id}/grants/{gid}/revoke` | R6 not on yourself; R4; R7 last global SYSTEM_ADMIN (rows locked); ends sessions |

Error codes: `DUPLICATE_USERNAME`, `GRANT_REQUIRED`, `ROLE_NOT_FOUND`, `SCOPE_NOT_FOUND`, `ROLE_EXCEEDS_YOUR_PERMISSIONS`,
`DUPLICATE_GRANT`, `SELF_CHANGE_NOT_ALLOWED`, `LAST_ADMIN`, plus `ACCESS_DENIED`, `NOT_FOUND`.

---

## User administration, actions (Step 6, File 5)
| Endpoint | Rules | Sessions |
| --- | --- | --- |
| `PUT /api/v1/users/{id}` | R5; `version` (409 on stale) | kept |
| `POST …/reset-password` | R5, not self, policy-checked; must change; also unlocks | ended |
| `POST …/unlock` | R5 | kept |
| `POST …/deactivate` | R5, not self, not the last global admin (R7) | ended |
| `POST …/activate` | R5 | kept |
R5 = `identity.user.manage` covers **all** of the user's active grants (else 403 "works outside your scope").

---

## Supervisor override (Step 6, File 6): `OverrideService`, `OverrideController`, `OverrideApprovals`, `V007`
`POST /api/v1/overrides` (cashier session) with supervisor username + password → 201 `{approvalToken, expiresAt, approvedBy}`.
Checks: cashier works at the location; supervisor's password (failures → supervisor's lockout), not must-change, holds
`sales.override` covering the location. Every failure → 422 `OVERRIDE_REJECTED`.
Token: 256-bit random, shown once, stored as SHA-256, valid 2 min, bound to action + target + location + cashier.
`OverrideApprovals.consume(...)` (for sales): atomic single use; false for anything that doesn't match.
Table `override_approval`: who asked, who approved, action, reason, expiry, consumed time; never deleted.
---

## Step 7 changes to identity (settings and audit)
| File | Change |
| --- | --- |
| `LoginPolicyProperties`, `PasswordPolicyProperties` | **removed**; their yml keys and `PP_LOGIN_*` / `PP_PASSWORD_MIN_LENGTH` env vars are gone |
| `AuthenticationConfig` | no longer enables those two properties classes (`BootstrapAdminProperties` stays) |
| `LoginAttemptService` | lockout values from `Settings`; audits login success/failure |
| `PasswordPolicy` | minimum from `Settings` (`minLength()`), read once per `check` |
| `AuthController` | sets the per-session idle timeout at login; audits logout |
| `PasswordService` | audits `PASSWORD_CHANGED` |
| `UserAdminService` | audits every action (see platform.md, "Where audit entries are written"); grant entries include the scope name as it was then |
| `OverrideService` | audits approved (actor = supervisor), rejected (independent, actor = cashier), used |
| `FirstAdminBootstrap` | audits `USER_CREATED` + `ROLE_GRANTED` with reason "First-admin bootstrap" (actor `system`) |

Identity depends on `shared.settings` and `shared.audit` only, never on `platform` (platform depends on `identity.api`).

### Before you change it
- [ ] An audit call goes **after** every rule check and the save, so a rejected change leaves no entry.
- [ ] Never put a password, temporary password, token or hash into an audit map (the guard rejects such keys).
