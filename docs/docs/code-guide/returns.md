# Returns

ADR-024. Customer returns live in `sales`, supplier returns in `procurement`. Both reuse inventory (`StockService`).

## Customer returns (credit notes)
- Screen: invoice page → **Return items** (`/sales/invoices/:loc/:invoice/return`) → credit note page with Print.
- API (per location): `GET invoices/{id}/returnable` · `POST returns/quote` · `POST returns` (201 / 200 replay) ·
  `GET returns/{id}` · `POST returns/{id}/print`. Rights: `sales.return` to take, `sales.read` to read/print.
- `SalesReturnService.price` is shared by quote and complete. Complete: invoice app lock (`sales.invoice:{id}`) →
  idempotent `clientRef` → product locks → price → refund checks → `RETURN` override consumed last → `SALES_RETURN`
  number → insert → `StockService.returnInto` per line (`CUSTOMER_RETURN`).
- Money: `ReturnMath.share` — pro rata by base quantity; the last return of a line takes exactly the remainder.
- Approval (`RETURN`, target `RETURN:<clientRef>`): outside `sales.return.window-days`, or any Rx / controlled line.
- Stock: `RESTOCK` → same batch at the shop; `QUARANTINE` → same batch at the branch's QUARANTINE location.
  An expired batch always goes to quarantine. Batch **status** is never changed by a return.
- Refunds: per tender, at most what it paid less earlier refunds (cash less change); cash always allowed.

## Supplier returns
- Screen: posted goods receipt → **Return to supplier** → draft editor → return page (Post / Cancel).
- API: `GET receipts/{id}/returnable` · `GET|POST supplier-returns` · `GET|PUT supplier-returns/{id}` ·
  `POST supplier-returns/{id}/post|cancel`. Rights: `procurement.read` / `procurement.return`.
- Post: **not** the drafter or last editor (`POSTER_IS_DRAFTER`); caps re-checked; `PURCHASE_RETURN` number;
  `StockService.issue` with `SUPPLIER_RETURN` (expired / quarantined stock allowed); value = receipt line cost (no VAT).
  Not enough on hand → inventory's `INSUFFICIENT_STOCK` (409) and nothing changes.

## Gotchas
- `PESSIMISTIC_FORCE_INCREMENT` bumps the version as it locks → compare with `version + 1`
  (supplier returns, goods receipts after F97). A plain `PESSIMISTIC_WRITE` lock compares directly.
- Dev databases need `SALES_RETURN` and `PURCHASE_RETURN` number series (Numbering page).

  Returned units are quarantined by **location**, never by `BatchStatus.QUARANTINED` — that status is for a whole
  batch (recall, block); one damaged strip must not stop the rest of the batch selling.