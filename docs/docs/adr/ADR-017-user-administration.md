# ADR-017: User administration - who may manage whom

**Status:** Accepted · **Date:** 2026-12-03 · **Related:** ADR-011, ADR-016, F34, F56, F58, F60

## Context
Admins at different levels (global, company, branch) manage staff. User administration is where privilege escalation
happens if rules are loose: a branch manager making themselves owner, or locking out their own boss.

## Decisions
| # | Rule |
| --- | --- |
| R1 | **See users:** `identity.user.read` at scope S shows users with at least one active grant inside S. GLOBAL sees all (incl. users with no grants). |
| R2 | **Create a user:** `identity.user.manage`; a non-GLOBAL admin must include **≥ 1 grant inside their own scope** in the same request. New users get a temporary password and must change it. |
| R3 | **Grant role R at scope S:** `identity.user.manage` covering S (MANAGE mode) **and** the admin holds **every permission of R** at a scope covering S. No escalation. |
| R4 | **Revoke a grant at S:** `identity.user.manage` covering S. |
| R5 | **Reset password, unlock, deactivate/reactivate user X:** `identity.user.manage` covering **all** of X's active grants. |
| R6 | **No self-harm:** nobody deactivates themselves or revokes their own grants. |
| R7 | **Last admin:** at least one active user with an active GLOBAL `SYSTEM_ADMIN` grant must always remain. |
| R8 | **Every change ends the target user's live sessions** (permissions are captured at login). |
| R9 | Every user-admin action is audited (who, whom, what, when): `audit_log` with F22/F55. |

## Consequences
- OWNER cannot grant SYSTEM_ADMIN (lacks `system.health.details`), so R3 keeps system administration separate from business ownership.
- BRANCH_MANAGER has no `identity.user.manage` (V004). If branch managers should manage their own staff, grant it in a
  migration; R3 then limits them to roles whose permissions they hold (e.g. CASHIER, STAFF).
- R7 must be checked inside the same transaction as the change, with the relevant rows locked (no race between two admins).