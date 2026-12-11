# Inventory (stock engine) — Step 9, ADR-021
## Schema (V018)
- `batch` (product + batch_no unique; expiry, mfg; status AVAILABLE/QUARANTINED/RECALLED/BLOCKED — expired is derived),
  `stock_balance` (one row per batch × location; on hand ≥ 0, reserved ≤ on hand), `stock_ledger` (append-only:
  one direction per row matching its type, balance_after ≥ 0, doc reference).
- Composite FK `(batch_id, product_id) → batch (id, product_id)` keeps the product copy honest.
- `DENY UPDATE, DELETE` on the ledger; `DENY DELETE` on batch and balance.
- Permissions: `inventory.read` (incl. cashiers), `inventory.adjust` (branch manager and up), by the location's company.
- Setting `inventory.near-expiry-months` (1–12, default 3, client-visible).
Tests: `InventorySchemaIntegrationTest`.

## Domain (Step 9, File 2)
- `Qty` (shared kernel, earlier step): base units, never negative, at most 3 decimals (validation), stored as
  DECIMAL(19,4); never rounds silently. Direction lives in the movement type. Pack conversion: `qty.times(packBaseQty)`.
  - Enums (`inventory.api`): `MovementType` (+ `isInbound()`), `BatchStatus` (+ `allowsIssue()`), `ExpiryState`,
  `InventoryErrors` (INVENTORY_RULES_VIOLATED 422 `violations`, INSUFFICIENT_STOCK 409 `available`/`requested`,
  REFERENCE_NOT_FOUND 422 `field`, BATCH_NOT_FOUND 404).
- Entities: `Batch` (number and dates fixed), `StockBalance` (`add`, `remove`, `available`), `StockLedgerEntry`
  (`@Immutable`; qty_in/qty_out set from the type).
- `BatchRules`: BATCH_NO_REQUIRED (medicines), BATCH_NO_INVALID, EXPIRY_REQUIRED / EXPIRY_NOT_TRACKED (by the product's
  setting), DATES_OUT_OF_ORDER, EXPIRY_MISMATCH (same number, other expiry). Numbers normalised: spaces removed, upper-case.
- `AutoBatchNumber`: AUTO-yyyyMMdd-n per product and day (S7). `Expiry`: expired from the day **after** the expiry date;
  near expiry = within the setting's months; month-only expiries are stored as the month's last day.
Tests: `QtyTest`, `BatchRulesTest`, `ExpiryAndAutoNumberTest`, `InventorySchemaIntegrationTest.everyJavaEnumValueIsAcceptedByTheDatabase`.

## StockService (Step 9, File 3) — `inventory.api.StockService`
- `receive` (OPENING, RECEIPT, ADJUSTMENT_IN): find-or-create batch (supplier number, or AUTO-yyyyMMdd-n for non-medicines),
  add to the balance. `issue` (ISSUE only from AVAILABLE, unexpired batches; ADJUSTMENT_OUT from any). `transfer`
  (TRANSFER_OUT + TRANSFER_IN, one transaction).
- One transaction each: lock (native `UPDLOCK, HOLDLOCK, ROWLOCK`, also locks the gap for new rows) → check → change
  balance → append ledger with `balance_after`. Transfers lock by location id ascending (no deadlocks).
- Joins the caller's transaction (sales/purchases post document + stock together).
- Errors: INVENTORY_RULES_VIOLATED (BatchRules codes + MOVEMENT_TYPE_INVALID, QTY_REQUIRED, PRODUCT_INACTIVE,
  BATCH_NOT_ISSUABLE, SAME_LOCATION), INSUFFICIENT_STOCK (available, requested), REFERENCE_NOT_FOUND, BATCH_NOT_FOUND.
- Product facts via `catalog.api.ProductCatalog` (no catalogue tables read directly).
Tests: `StockServiceIntegrationTest` (rules, transfer, ledger = balance, 20-thread race, concurrent auto numbers,
concurrent first receipt of a batch).

## FEFO (Step 9, File 4) — `inventory.api.FefoAllocator`
- Eligible: AVAILABLE, not expired (Nepal date; usable through the expiry day), available > 0, this location.
  Order: expiry ascending, no-expiry last, then batch id (receipt order).
- `plan(location, product, qty)` — read only; lines with batch, expiry, `ExpiryState` (near expiry from the setting),
  qty; `covered`, `complete()`.
- `issue(...)` — all or nothing: unlocked snapshot for the order → lock each row in that order → re-read → take
  `min(wanted, available)` (`DefaultStockService.takeUpTo`) → INSUFFICIENT_STOCK (available, requested) rolls everything back.
- Same lock order for every caller (no deadlocks). Step 10 (POS): plan to show the batch, issue on payment, re-plan on
  INSUFFICIENT_STOCK.
Tests: `FefoIntegrationTest` (order and split, skips, all-or-nothing, plan + near expiry, no-expiry FIFO, 10-thread race).

## Stock API (Step 9, File 5) — `/api/v1/inventory/locations/{locationId}`
| GET | Returns |
| --- | --- |
| `/stock?q=&page=&size=` | per product in stock: on hand, available, batch count, nearest expiry + state (by name) |
| `/products/{id}/batches` | batches with stock, FEFO order |
| `/near-expiry?page=&size=` | expired + near-expiry batches with stock, soonest first |
| `/products/{id}/card?page=&size=` | ledger rows newest first (at, by, type, batch, in/out, batch balance after, doc, reason) |
| `/products/{id}/fefo?qty=` | FEFO plan (read only) |
- Access: `inventory.read` must cover **that location** (`OrganizationHierarchy.targetOf` + `ScopeAccess.covers`, READ):
  GLOBAL, its company, its branch, or the location itself. Unknown location → 403 (no id probing). Other /inventory URLs denied.
- Read models join product/unit for names (ADR-021 S13); writes never touch other modules' tables.
Tests: `InventoryApiIntegrationTest` (sums, FEFO order, near expiry incl. expired, card, plan, scope matrix, bad qty).

In inventory.md, under "Stock documents", add the endpoint table above, plus these notes:
Posting locks all products in id order, then applies lines grouped by product, inbound first.
A failed posting rolls everything back, including the document number.
A document id is only reachable through its own location (404 otherwise).
A reject needs a second person and a reason; to withdraw your own submission, cancel it.

## Stock screens (Step 9, File 7a) — /stock
Location picker (GET /api/v1/inventory/locations: only what inventory.read covers; remembered per browser, server re-checks),
Stock tab (search, on hand/available, nearest expiry tag), Near expiry tab (expired red, near amber),
product drawer: batches in FEFO order + stock card (Nepal time).

## Stock documents screens (Step 9, File 7b) — /stock/documents, /stock/{locationId}/documents/{id}
List per location (All / Awaiting approval / Drafts, type filter; own submissions tagged "needs another person").
Detail: header, lines (product names via read join, S13), actions by status — DRAFT: submit (ADJ) / post (OPN) / cancel;
SUBMITTED: approve+post or reject (with reason) for anyone but the submitter, cancel; final: read only.
Buttons are hints; the server enforces four eyes, status, version and location scope. Problems show per line (details.lines).

Editor (7c): /stock/{loc}/documents/new?type=OPENING|ADJUSTMENT and /{id}/edit (drafts only; inventory.adjust).
Opening lines: product, batch no (blank = auto for non-medicines), mfg/expiry, qty. Adjustment lines: product → batch in stock here,
direction, reason filtered by direction (S16), note, qty. Save = draft only (PUT with version); stock moves on post/approve.

> Status: built in Step 9 — quantities only (no cost yet), opening + adjustments, FEFO, stock card, near expiry.
> Receipts come with procurement, sales issues with POS, transfers' documents with the transfer step.

add "StockService.lockProducts (public), BatchValues (cost/MRP per batch for pricing)."

"StockService.returnInto: back into a known batch at its current cost (CUSTOMER_RETURN); takes the product lock because it may create the balance row."