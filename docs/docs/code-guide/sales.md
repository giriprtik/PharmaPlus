# Sales (POS)

ADR-023. Module `np.pharmaplus.sales` (`api` / `internal`). Retail counter sales: one call issues an invoice and moves stock.

## Flow
1. **Quote** — `POST /api/v1/sales/locations/{locationId}/quote` (`sales.sell`). Prices the cart, plans FEFO batches,
   lists problems and shortages, says whether a prescriber or an approval is needed. Never changes stock.
2. **Complete** — `POST …/invoices` (`sales.sell`). Same pricing under locks, then issue. **201** when created,
   **200** with the same invoice when this `clientRef` was already issued (S2 — a retry never sells twice).
3. **Read** — `GET …/invoices/{id}`, day list `GET …/invoices?date=&q=&page=&size=` (`sales.read`).
4. **Print** — `POST …/invoices/{id}/print` (`sales.read`). Records the print; copy 1 is the original, later ones are copies.

## Complete, step by step (`SaleService.completeSale`)
1. App lock `sales.cart:{location}:{clientRef}` → if the invoice exists, return it (`created=false`).
2. `StockService.lockProducts` (id order) → re-price and re-plan **under the locks**, so the plan is what issue takes.
3. Problems → 422 `SALES_RULES_VIOLATED`; payments checked (`SaleMath.paymentViolations`).
4. Overrides consumed **last** (`DISCOUNT_ABOVE_LIMIT`, `BELOW_COST_SALE`; target `SALE:<clientRef>`), so a refused sale
   doesn't burn a supervisor's token (the consume rolls back with the 403).
5. Number (`SALES_INVOICE`), insert invoice + lines + payments, then `stock.issue` per line with
   `DocRef(SALES_INVOICE, invoiceId, lineId)`. Audit `SALES_INVOICE_ISSUED`.

## Pricing (S3–S5, `SaleMath`)
- Price = batch MRP per base unit × pack size; **MRP includes VAT**, VAT backed out as `net × r / (100 + r)`.
- A cart line can become several invoice lines (one per batch). A batch share that doesn't divide evenly into the
  pack is priced **in base units** (pack of 3, 7 left → 7 tablets, not 2.3333 packs).
- Discount above `sales.discount.max-without-override-percent` needs `DISCOUNT_ABOVE_LIMIT`; a net price below
  batch cost needs `BELOW_COST_SALE`. Cost never leaves the server in any view.

## Error body (422)
`code`, `violations` (codes), `lines` (`{line, code}`, line 0 = whole sale), `shortages` (`{line, available}` in base units).
403 `OVERRIDE_REQUIRED` carries `action`.

## Tables (V025, V026)
`sales_invoice`, `sales_invoice_line`, `sales_payment` — `@Immutable`, `DENY UPDATE, DELETE`.
Unique `(company_id, doc_no)` and `(location_id, client_ref)`.
`sales_invoice_print` — append-only (`SchemaGuard.APPEND_ONLY`), unique `(sales_invoice_id, copy_no)`;
copy numbers taken under `UPDLOCK, HOLDLOCK`.

## Invoice view extras
`seller` (company/branch name, address, phone, PAN — read live, see F91), `invoiceDateBs`, `amountInWords`
(`shared.text.AmountInWords`, Nepali grouping).

## Frontend (`src/sales/`)
- `cart.ts` — pure cart; `toRequest` leaves rows without a pack out and returns `rowKeys` so server line *n* maps
  back to its row. New `clientRef` only after success or "New sale".
- `PosPage` — scan (Enter → `lookupBarcode`, the barcode picks the pack) or search; quote debounced 300 ms;
  Pay enabled only when the quote is fresh and clean; F2 new sale, F9 pay. `OVERRIDE_REQUIRED` → supervisor modal →
  token → the same cart completes again.
- `SalesInvoicesPage` (day list), `InvoicePage`, `PrintButton` + `InvoicePrint` (80 mm, `print.css`).
- Only `allowsSale` locations are offered; the server still decides per location.

## Gotchas
- `sp_getapplock` needs an open transaction: read a table first (standards — SQL Server traps).
- After any DTO change: restart the backend **before** `npm run api:types`.
- React Compiler is on: no hand-written `useCallback`/`useMemo` with dependencies it can't match.
## Dev setup (one time per company)
On the **Numbering** page, add a series for each document type before first use, or the first document fails
with `SERIES_NOT_CONFIGURED`:
- `SALES_INVOICE`, e.g. `SI-{FY_SHORT}-{SEQ}`
- `SALES_RETURN` (credit notes), e.g. `CN-{FY_SHORT}-{SEQ}`
Tests insert their own `doc_series` rows; only a real (dev or production) database needs this.
