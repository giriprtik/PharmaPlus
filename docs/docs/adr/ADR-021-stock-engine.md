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
  - **S13 Read models may join.** Stock list queries (read only) join `product`/`unit_of_measure` for names and units.
  Writes never touch another module's tables; they go through its API (e.g. `ProductCatalog`).
  - **S14 Stock documents.** Opening stock and adjustments are documents (`stock_document` + lines) at one location.
  Stock moves only when a document is POSTED, in one transaction, all lines or none.
  Statuses: DRAFT → SUBMITTED → POSTED | REJECTED; DRAFT/SUBMITTED → CANCELLED. Never deleted.
- **S15 Four eyes.** Every ADJUSTMENT (in or out) is posted by a different user than the one who submitted it,
  both holding `inventory.adjust` (MANAGE) at the location. Enforced in code and by a DB CHECK.
  OPENING posts directly (one person). No value threshold yet: costs arrive with procurement (S10).
- **S16 Reasons.** DAMAGED, EXPIRED, LOST, THEFT (out only); FOUND (in only); COUNT_CORRECTION, OTHER (either).
  OTHER needs a note. Opening lines have no reason.
- **S17 Opening window.** OPENING may post only while the location has no non-OPENING ledger rows.
  Numbers: `shared.numbering` series OPN / ADJ per company; ADJ numbered at submit, OPN at post.
- Typed batch numbers may not start with `AUTO-` for a batch that doesn't exist yet (would collide with S7).

## Consequences
- Reports and audits read the ledger; nothing is lost when a balance is wrong, because it can be rebuilt.
- Every later module (procurement, POS, hospital) moves stock only through `StockService` — never by writing tables.
- A deleted or edited ledger row is impossible for the application login.

    Movements that may insert a batch or balance row (receive, transfer) first take
  `sp_getapplock('inventory.product:{productId}', Exclusive, Transaction)`, then row locks in location order.
  Issues don't (they never insert). Reason: HOLDLOCK on a missing key + insert into that range deadlocks between two
  first receipts (found by the concurrent tests). Auto batch numbering is a plain count under this lock.