# ADR-024: Customer and supplier returns

Status: Proposed (Step 12) · Builds on ADR-016 (overrides), ADR-021 (stock), ADR-022 (procurement), ADR-023 (sales)

## Context
An issued invoice never changes (ADR-023 S9); corrections are returns. Goods come back from customers (refund + credit
note) and go back to suppliers (expired / damaged). Both must keep stock, cost and tax consistent with the originals.

## Decisions — customer returns
- **R1 Against an invoice, line by line.** A return names the invoice and, per line, the invoice line and a quantity
  in that line's pack. Total returned per invoice line ≤ what was sold. Partial and repeated returns allowed.
  An app lock `sales.invoice:{id}` serialises returns of one invoice.
- **R2 Idempotent.** Each return carries a `clientRef`; unique `(location_id, client_ref)`; a retry returns the same
  credit note (as ADR-023 S2). Returns are taken only at the location that issued the invoice.
- **R3 Window and approval.** Within `sales.return.window-days` (default 7) of the invoice date the cashier returns alone.
  After the window, or when any returned line is prescription-only or a controlled drug, a supervisor approves:
  override `RETURN`, target `RETURN:<clientRef>`, consumed last (as ADR-023).
- **R4 Money.** Each returned line refunds its share of the original line: gross, net and VAT pro rata by base
  quantity, 2 dp; taxable = net − VAT; discount = gross − net. The **last** return of a line takes exactly what is
  left, so returns never drift from the invoice by a paisa. No new pricing, no new discount.
- **R5 Credit note.** Number series `SALES_RETURN`; immutable header, lines and refunds (`DENY UPDATE, DELETE`);
  carries the original invoice number; printed like an invoice (copy marking as S11).
- **R6 Refund in the original tender.** Per method, a refund may not exceed what that method paid less what it has
  already refunded (cash: less change given). Cash is always allowed (the cashier may switch). Refunds add up exactly
  to the return total. The UI proposes card/QR first, then cash.
- **R7 Where stock goes.** Per line: `RESTOCK` → back into the same batch at the selling location;
  `QUARANTINE` → the same batch at the branch's active `QUARANTINE` location (none → refused). A batch already expired
  on the return date always goes to quarantine. Ledger type `CUSTOMER_RETURN`, DocRef `(SALES_RETURN, returnId, lineId)`,
  at the batch's current unit cost (average unchanged).
- **R8 Who.** `sales.return` (counter roles that sell); reading credit notes is `sales.read`.

## Decisions — supplier returns
- **R9 Against a posted goods receipt line**, from a location of that receipt's branch (the shop, or quarantine).
  Qty ≤ received (incl. free) − already returned for that line, and ≤ on hand at that location in that batch.
- **R10 Draft → post, two people** (as ADR-021 adjustments): drafting needs `procurement.return`; posting needs the
  same permission **and** a different user from the one who drafted. Posting issues stock (`SUPPLIER_RETURN`)
  at the receipt line's landed cost; number series `SUPPLIER_RETURN`.
- **R11 Value only.** The return records the value owed back by the supplier; payables / debit notes come with finance.

## Consequences
- New: `StockService.returnInto(...)`, movement types `CUSTOMER_RETURN` / `SUPPLIER_RETURN`, doc types
  `SALES_RETURN` / `SUPPLIER_RETURN`, permissions `sales.return` / `procurement.return`, setting
  `sales.return.window-days`.
- Releasing quarantined stock back to sale is a normal transfer (existing).
- Out of scope: same-day void (a full return does it), exchanges (return + new sale), cash-drawer reconciliation,
  payables.

## Questions
- **Q-RET 1** — Is 7 days the right return window, and should it differ for prescription items?
- **Q-RET 2** — Are any categories never returnable (cold-chain, opened controlled drugs) even with approval?
- **Q-RET 3** — Supplier returns: does the supplier usually take expired stock back for credit, replacement, or not at
  all (then it is a write-off / disposal)?