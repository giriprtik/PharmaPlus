S1 Sale in one call. The POS builds the cart on the client. A quote call returns prices and the batches FEFO would pick, without touching stock. Complete posts the sale: lock, pick FEFO again, issue stock, number the invoice, record payment, all in one transaction. If stock ran out since the quote, the sale is refused with the new available quantity, and nothing changes.
S2 Batch-wise lines. A cart line that spans two batches becomes two invoice lines. Each carries its batch number, expiry and MRP, as pharmacy invoices normally show.
S3 MRP includes VAT. For a STANDARD product, VAT is taken out of the price: vat = round2(net × r ÷ (100 + r)). For EXEMPT products the VAT is 0. The rate used is stored on the invoice. (To confirm with Ramesh sir; see Q-SAL 1.)
S4 Discounts. Per line or for the whole invoice, as a percentage. Anything above the cashier limit needs an approved, unused override token (ADR-016), and using it is audited as OVERRIDE_USED.
S5 Payment. CASH, CARD and QR (eSewa / Khalti / Fonepay, with a reference). The tenders must add up to at least the total; change is computed for cash. Credit sales come with distribution and receivables.
S6 Numbering. SALES_INVOICE series, per branch when the branch has its own series. An invoice is final once issued; corrections are sales returns (credit notes), which come in a later step.
S7 Where. Only at locations with allows_sale. Permissions: sales.sell (counter) and sales.read; sales.override already exists.
S8 Margin. Each invoice line stores the cost of what it took, from the batch cost (4a). That gives margin per line and cost of goods sold without recalculating later.


# ADR-023 Sales / POS (retail counter)
Status: Accepted (Step 11) · Builds on ADR-016 (overrides), ADR-021 (stock), ADR-022 (batch cost & MRP)

## Decisions
- **S1 One-call sale.** POS keeps the cart; `quote` prices it and shows the FEFO batches (no stock change);
  `complete` posts it in one transaction: product locks → FEFO issue → batch-wise lines → number → payments.
  Stock gone since the quote → refused with what is available now; nothing changes.
- **S2 Idempotent.** Every cart carries a client reference (UUID). (location, clientRef) is unique: a retried
  `complete` returns the invoice already issued. The same reference is the override target (`SALE:<clientRef>`).
- **S3 Batch-wise lines.** A cart line spanning batches becomes one invoice line per batch (batch no., expiry, MRP).
- **S4 Price = MRP.** Unit price per pack = round2(batch MRP per base unit × pack size); loose units use the base pack.
  Never above MRP. A batch without MRP can't be sold (NO_MRP) — receive it with an MRP first.
- **S5 MRP includes VAT** (Q-SAL 1). STANDARD: vat = round2(net × r ÷ (100 + r)), taxable = net − vat;
  EXEMPT: vat 0. Rate stored on the invoice.
- **S6 Discounts.** Line % (or one invoice % applied to lines without their own). Above
  `sales.discount.max-without-override-percent` → an override token for DISCOUNT_ABOVE_LIMIT; a line priced below
  the batch cost → BELOW_COST_SALE. Tokens are consumed (one use, audited OVERRIDE_USED).
- **S7 Prescriptions.** Lines of prescription-required products need prescriber name + NMC no. on the invoice.
- **S8 Payment.** CASH / CARD / QR (with reference). Paid ≥ total; change only from cash. Credit sales: later step.
- **S9 Numbering & immutability.** SALES_INVOICE series (branch series wins; numbers unique per company = per PAN).
  Invoice, lines and payments are never updated or deleted (DENY); corrections are sales returns (later step).
- **S10 Where & who.** Only at locations with allows_sale. `sales.sell` (counter), `sales.read`; overrides need
  `sales.override` (ADR-016). Each line stores the cost it took (margin, COGS).
- **S11 (added during build)** — Prints are recorded in an append-only `sales_invoice_print`; copy 1 is the original,
  later prints are marked "COPY n". Printing needs only `sales.read`.

## Not now
Offline sales (own step), sales returns / void, credit customers, CBMS/IRD real-time sync (Q-SAL 3), bill rounding (Q-SAL 4).