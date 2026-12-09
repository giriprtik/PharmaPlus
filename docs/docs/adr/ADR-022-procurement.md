# ADR-022 Procurement (suppliers, purchase orders, goods receipts)
Status: Accepted (Step 10) · Builds on ADR-021 (stock engine)

## Decisions
- **P1 Suppliers** — one shared master (like the catalogue, ADR-020 C15): code (A–Z 0–9 -, 2–30, unique), name,
  PAN/VAT no. (9 digits, unique), DDA licence no., address, phone, email, contact person, active. Never deleted
  (deactivate hides from pickers). `procurement.read` / `procurement.supplier.manage`, any scope.
- **P2 Money** — NPR amounts DECIMAL(19,2), rates DECIMAL(19,4); each line rounds half-up to the paisa, totals sum rounded lines.
- **P3 VAT** — the product's VAT category decides taxability; rate from setting `tax.vat.rate-percent` (default 13);
  VAT on the paid amount after discount; free quantity carries no VAT.
- **P4 Free quantity** — lines have qty and freeQty; stock receives both; landed unit cost
  = (qty × rate − discount) ÷ (qty + freeQty), without recoverable VAT.
- **P5 Batch cost & MRP** — batch gets unit_cost and mrp. A repeat receipt of a batch: cost becomes the weighted average,
  MRP must match (else rejected, like expiry in S6). Ledger rows snapshot unit_cost for valuation.
- **P6 Purchase order** — per company + receiving location; DRAFT → ORDERED → PARTIAL → RECEIVED | CLOSED | CANCELLED;
  numbered (PURCHASE_ORDER); no stock effect. Optional: a GRN may stand alone.
- **P7 Goods receipt** — location, supplier, supplier invoice no. + date (unique per supplier). Posting = one transaction:
  StockService.receive(RECEIPT) per line, batch cost/MRP, PO received quantities. Posted is final; corrections are purchase returns.
- **P8 Permissions** — `procurement.order.manage` (POs), `procurement.receive` (GRNs), at the receiving location (ScopedAccess.covering).

## Not now
Supplier dues/payments (finance step), purchase returns (next file set), costs on opening stock (F85).

gross     = round2(qty × rate)
discount  = round2(gross × discount% ÷ 100)
net       = gross − discount
vat       = vatable ? round2(net × vatRate ÷ 100) : 0         (free quantity: no VAT)
total     = net + vat
received  = (qty + freeQty) × packSize                        (base units into stock)
unitCost  = net ÷ received, 4 decimals, half-up                (landed cost per base unit, without VAT)