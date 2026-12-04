# ADR-018: Platform services - settings, audit log, BS calendar

**Status:** Accepted · **Date:** 2026-12-03 · **Amends:** ADR-013 · **Related:** ADR-014, ADR-016, F20, F22, F55, F64, F67–F73

## Context
Step 7 builds the services every later module depends on: admin-adjustable values (POS discount limit, offline capacity,
lockout), a provable record of who did what (IRD EBP §6ञ, DDA), and Bikram Sambat dates with fiscal years
(IRD invoice numbering). These are cross-cutting: identity reads settings, every module writes audit, invoicing needs the calendar.

## Decisions

### D1. Contracts in the shared kernel, implementations in `platform`
`shared.settings`, `shared.audit`, `shared.calendar` hold the interfaces and value types; `platform.internal` implements them.
Reason: identity needs settings and audit, and platform's security rules need `identity.api`. Putting the contracts in
`platform.api` would create a dependency cycle.

### D2. Settings: defaults in code, only changes stored, ranges are security floors
| Choice | Why |
| --- | --- |
| `SettingKey` enum holds key, type, default, min, max, client visibility | a release can add a setting without a data migration; one reviewable list |
| `app_setting` stores **only admin-changed values**; reset = delete the row | no seeded rows to keep in sync with code |
| Ranges are floors (password minimum ≥ 10, lockout attempts 3–10, idle timeout 5–120) | the admin panel can never weaken the security baseline |
| Global only for now | per-company overrides need a real customer need and company-aware reads (F64) |
| 30 s read snapshot, cleared after commit | login reads settings on every attempt; multi-server installs converge within 30 s |
| Idle timeout fixed **per session at sign-in** | an admin's change never cuts off a cashier mid-sale |

**Deviation from ADR-013:** ADR-013 planned per-company settings with seeded defaults and keys like `session.idle-minutes`
(1–240) and `login.max-failed-attempts` (3–20). Implemented: global, defaults in code, keys
`security.session.idle-timeout-minutes` (5–120), `security.lockout.max-attempts` (3–10),
`security.lockout.duration-minutes` (5–1440), `security.password.min-length` (10–64). Tighter ranges = higher floors.
`session.max-hours` (absolute timeout) stays in `application.yml` for now.

### D3. Audit log: one writer, two transaction modes, no secrets
| Choice | Why |
| --- | --- |
| `record` joins the caller's transaction | the log never claims a change that rolled back |
| `recordIndependently` commits on its own | denials that must be kept (rejected overrides) survive the request's rollback |
| Append-only enforced by the **database** (`DENY UPDATE, DELETE` to `pp_runtime`, V001) | code bugs or a compromised app can't rewrite history |
| before/after = chosen fields only; secret-looking keys refused | the audit log must not become a store of passwords, hashes or tokens |
| Unknown typed usernames never stored | people type passwords into the username box |
| Actor, client IP, correlation ID filled by the writer | consistent rows without every call site repeating it |
| Read API GLOBAL-only, `hasMore` paging | rows have no company yet (F69); counting a growing table per page is slow |
| Retention/archiving deferred | needs the legal retention period (Q17) and SQL Server Express size planning (F22) |

### D4. BS calendar: data in the database, trust level per year, never guess
| Choice | Why |
| --- | --- |
| Month lengths in `bs_calendar_year`, one row per year with its own 1 Baisakh date | corrections by migration (later an admin screen, F71) without a release; one bad year can't silently shift others |
| Data = the team's adbs library (`dhiraj-var/adbs`), not the library itself | same dates as the team's other systems, without a JitPack dependency or bundled data that needs a release to fix |
| Status per year: `OFFICIAL` / `PUBLISHED_SOURCES` / `PROJECTED` | future years are projections, and published libraries disagree on them (verified 2026-12-03) |
| Broken data stops startup; outside the data → 422 | a wrong date on an invoice is worse than a clear error |
| "Today" is the Nepal date (`Asia/Kathmandu`) | at 00:15 NPT the UTC date is still yesterday |
| Yearly readiness check: banner + daily log, window = setting (default 30 days) | someone must confirm each new year before 1 Baisakh; nobody remembers that unprompted |
| Admins can **confirm** a year (audited) but not edit month lengths | a wrong edit shifts every later date; editing needs a careful screen (F71) |

## Consequences
- Every new module writes audit through `shared.audit` and reads tunables through `shared.settings`; no new `pharmaplus.*` yml
  keys for business values.
- Each year, before 1 Baisakh, an admin must confirm (or support must correct) the next year's calendar. Until Ramesh sir's
  check (Q-CAL-1), every startup logs a review warning. That's intended.
- PharmaPlus and adbs must be updated together when a year changes (Q-CAL-4).
- Open: F64 (per-company settings), F67/F22 (audit retention), F68 (`ACCOUNT_LOCKED`), F69 (company-scoped audit),
  F71 (calendar admin screen), F72 (confirm years), F73 (email/SMS alerts).
