# ADR-016: Retail POS - roles, overrides, suspend/recall, offline, keyboard-first

**Status:** Accepted (defaults may be revised with Ramesh sir; Q14 release-1 scope)
**Date:** 2026-12-03
**Related:** ADR-011 (sessions), ADR-013 (configurable product), ADR-014/015 (IRD compliance), F21, F22, F34

## Context
PharmaPlus ships its own retail POS (no third-party POS), plus an admin dashboard for configuration and management.
Counters are shared PCs, used with keyboard and mouse, often **keyboard only**. Internet in Nepal is not always reliable,
so the POS must keep selling for a while without a connection. Cashiers must not perform sensitive actions alone.

## Decisions

### D1. Roles and permissions
- New role **`CASHIER`**, granted at **LOCATION** scope (a register belongs to one location).
- Sensitive actions need permission **`sales.override`**, held by supervisor/admin roles (`BRANCH_MANAGER`, `OWNER`, `SYSTEM_ADMIN`).
- Code checks permissions, never role names (as everywhere).

### D2. Actions that need an override (defaults; each is a setting, ADR-013)
| Action | Default |
| --- | --- |
| Void / cancel a bill | override |
| Discount above limit | override above **5%** (setting) |
| Price change at the counter | override |
| Sale return / refund | override |
| Selling below cost | override |
| Reprint of an original bill (printed "Copy of Original", counted, IRD) | override |

### D3. Supervisor override flow (step-up approval)
1. Cashier attempts the action; the POS asks for approval.
2. A supervisor enters **their own** username + password on the cashier's screen (the cashier stays logged in).
3. Backend verifies the supervisor holds `sales.override` **at that location**, then issues a **one-time approval token**
   bound to: action type + target (e.g. bill id) + terminal + short expiry (e.g. 2 min).
4. The action is sent with the token; the backend consumes it (single use).
5. Audit records **cashier + supervisor + action + reason**.
Failed supervisor attempts count toward the supervisor's lockout (same rules as login).
**Offline:** override-only actions are **blocked** while offline (no way to verify safely). Revisit if it hurts in practice.
Implemented in Step 6, File 6 (POST /api/v1/overrides, OverrideApprovals.consume)

### D4. Terminals (registers)
- Each register is **registered** once by an admin and bound to a **location**; it receives a terminal credential stored in
  that browser. Bills record **user + terminal**.
- Only registered terminals may sell, and only registered terminals may work **offline**.
- A terminal can be revoked centrally (lost PC, closed counter).

### D5. Suspend and recall (park a sale, resume on any register at the same location)
- **Online:** a suspended sale is stored **on the server**, visible to all registers at that location.
- Recalling **locks** it to one register (no two cashiers finishing the same sale).
- Suspended sales **expire** (setting, default: end of business day) and never reserve stock.
- **Offline:** a sale suspended while offline stays on that register until it syncs.
- Cashier hand-over: each cashier logs in as themselves (no shared logins, no PIN quick-switch in release 1).

### D6. Offline mode (store locally, push when back online)
- Registers keep a local copy of what selling needs: products, prices, batches/expiry, stock snapshot, tax rules
  (each with a version), stored in the browser (IndexedDB).
- Offline sales go into a local **outbox**; each sale has a client-generated **UUID** so a retried sync can never create
  a duplicate (idempotent).
- **Capacity limit** (settings): max **N offline bills** or **H hours** offline, whichever comes first (defaults to be
  agreed, e.g. 300 bills / 24 h). At the limit the register stops selling and says why.
- **Bill numbers offline:** each terminal holds a **pre-reserved block** of invoice numbers from its series while online
  (IRD requires gap-free sequential numbering). Offline it uses the block; an exhausted block also stops sales.
  Requires `doc_series` (Step 7) and IRD confirmation (Q-POS-1).
- **Stock:** an offline sale is a fact (goods already handed over). The server **accepts** it on sync even if stock went
  negative and flags it for review; it never silently rejects a real sale.
- **Prices:** the server honours the price version the register used offline; differences are reported.
- **Not allowed offline:** credit sales (credit limit + 45-day rule can't be checked), override actions (D3), narcotic
  sales (register rules), new logins (a cashier already logged in may continue; a new one needs the server).
- **Data on the PC:** minimal; synced sales are removed locally; local data is cleared when the terminal is revoked.
- **CBMS/IRD reporting** happens after sync, using the original sale time (Q-POS-2).

### D7. Keyboard-first
- Every POS action has a **shortcut**; the whole sale can be completed without a mouse. Shortcuts are shown on the
  buttons and in an on-screen help (**F1**). Barcode scanners work as keyboards.
- Initial map (to be refined with counter staff):

| Key | Action |
| --- | --- |
| F1 | Shortcut help |
| F2 | Search product (name / generic / barcode) |
| F3 | Customer |
| F4 | Change quantity of selected line |
| F5 | Discount (override if above limit) |
| F6 | Remove selected line |
| F8 | Suspend sale |
| F9 | Recall suspended sale |
| F10 | Return / refund (override) |
| F12 | Pay / complete sale |
| ↑ / ↓ | Move between lines |
| Enter | Confirm |
| Esc | Back / close dialog |
| Ctrl+P | Reprint (override, "Copy of Original") |

- Admin dashboard: fully keyboard navigable too (Tab order, Enter to save, Esc to close); shortcuts only where frequent.
- Shortcut labels are translated (i18n); keys avoid browser-reserved combinations (Ctrl+W/T/N, F5 refresh is
  intercepted only inside the POS screen).

## Consequences
- Step 6 (user administration) seeds `CASHIER`, `sales.override`, and builds the **override (step-up) endpoint** + tests.
- Terminals, suspend/recall, POS screens: **Step 11 (POS online)**. Offline mode: **Step 12 (POS offline)**, its own
  step because of numbering, sync and conflict handling.
- New settings (Step 7): override rules, discount limit, offline capacity, suspended-sale expiry.

## Open questions (must be answered before Step 12)
| # | Question | Ask |
| --- | --- | --- |
| Q-POS-1 | Are per-terminal pre-reserved invoice number blocks acceptable under IRD rules (sequential, no gaps per series)? | IRD / accountant |
| Q-POS-2 | Can bills issued offline be reported to CBMS after sync with their original time? Any time limit? | IRD |
| Q-POS-3 | Offline capacity defaults (bills / hours) | Ramesh sir |
| Q-POS-4 | Any other action that needs an override (e.g. narcotics, price below MRP)? | Ramesh sir |