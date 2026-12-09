# ADR-021: Stock engine — batches, append-only ledger, balances

**Status:** Proposed (Step 9) · **Date:** Dec 2026 · **Builds on:** ADR-020 (catalogue: base units, fixed pack sizes)

## Context
Every quantity PharmaPlus reports — what's on the shelf, what was sold, what expired — must be provable from history.
Several counters and branches sell from the same stock at the same time. Clients stock medicines with supplier batch
numbers and expiry dates, but also bandages and diapers that often have neither.

## Decisions
- **S1 Grain.** Stock lives at **batch × location**, in the product's **base unit** (ADR-020 C18). Quantities are
  `DECIMAL(19,4)`, like pack sizes.
- **S2 Append-only ledger.** Every change is a `stock_ledger` row (movement type, qty in or out, balance after, the
  document that caused it). Rows are never updated or deleted (`DENY UPDATE, DELETE`); a mistake is corrected by a new,
  opposite movement.
- **S3 Balance is a projection.** `stock_balance` (one row per batch × location) is updated in the same transaction as
  the ledger and can always be rebuilt from it. A test checks they agree.
- **S4 Never negative.** `CHECK (qty_on_hand >= 0)` on the balance and `balance_after >= 0` on the ledger; the service
  refuses first with `INSUFFICIENT_STOCK` (available quantity in the details).
- **S5 Concurrency.** Balance rows are locked (`UPDLOCK, ROWLOCK`) in a fixed order (batch id) before changing, so two
  counters selling the last strip can't both succeed, and lock order can't deadlock.
- **S6 Batches.** `batch` = product + batch number (+ expiry, + manufacture date). The same batch number with another
  expiry is refused. Expiry is required when the product tracks expiry (ADR-020). Status: AVAILABLE, QUARANTINED,
  RECALLED, BLOCKED; "expired" is derived from the date, never stored, so nothing has to run at midnight.
- **S7 Batch numbers.** MEDICINE needs the supplier's batch number. Other kinds get an automatic one when none is given
  (`AUTO-yyyyMMdd-n`, marked as automatic).
- **S8 Near expiry.** Setting `inventory.near-expiry-months` (1–12, default 3; questionnaire B-3, confirm with
  Ramesh sir).
- **S9 Movement types (now):** OPENING, RECEIPT, ISSUE, TRANSFER_OUT, TRANSFER_IN, ADJUSTMENT_IN, ADJUSTMENT_OUT. Sales,
  returns and purchases add theirs in later steps (a migration widens the CHECK).
- **S10 Quantities only.** Cost and valuation arrive with procurement; the ledger gains cost columns then.
- **S11 Opening stock** is entered on a screen (OPENING movements); Excel import is a follow-up.
- **S12 Permissions.** `inventory.read` (stock on hand, stock card; incl. cashiers) and `inventory.adjust` (opening
  stock, adjustments), checked against the **location's** company scope.

## Consequences
- Reports and audits read the ledger; nothing is lost when a balance is wrong, because it can be rebuilt.
- Every later module (procurement, POS, hospital) moves stock only through `StockService` — never by writing tables.
- A deleted or edited ledger row is impossible for the application login.