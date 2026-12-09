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