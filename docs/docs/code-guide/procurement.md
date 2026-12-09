# Procurement module (Step 10)
ADR-022. Suppliers (File 1): shared master — /api/v1/procurement/suppliers (GET list/search q by name/code/PAN, GET one,
POST create, PUT update with version, POST activate/deactivate). procurement.read / procurement.supplier.manage, any scope.
PAN typed with spaces/dashes is stored as 9 digits; code and PAN unique (409 DUPLICATE_SUPPLIER_CODE / DUPLICATE_PAN).
Tests: SupplierIntegrationTest.

## Line math (File 2) — PurchaseLineMath, ADR-022 P2–P4
Lines are in packs: gross = qty×rate, discount%, net, VAT (vatable only, on net; free qty none), total.
Stock receives (qty+free)×packSize base units at unitCost = net ÷ base units (4 dp, no VAT).
Each step rounds half-up to the paisa; document totals add rounded lines. VAT rate: setting tax.vat.rate-percent (13), stored per line.

## Purchase orders (File 3) — /api/v1/procurement/locations/{locationId}/orders
DRAFT (edit, PUT with version) → order (number PO-…, order date = today, re-checked) → PARTIAL/RECEIVED by GRNs → CLOSED;
cancel while nothing is received. Lines: product + purchasable pack (ProductCatalog.pack), qty/free in packs, rate per pack,
discount %. Pack name/size and VAT flag are snapshotted; amounts use the current VAT rate (POs aren't tax documents).
Access: procurement.read / procurement.order.manage covering the receiving location. Other location's id → 404.

## Goods receipts (File 4b) — /api/v1/procurement/locations/{locationId}/receipts
DRAFT (edit/cancel) → post: PO locked → re-checked → number (GRN) → per line, in product order,
StockService.receive(RECEIPT, Valuation(unit cost per base, MRP per base)) → line amounts/cost/batch stored →
PO received_qty + PARTIAL/RECEIVED → totals + VAT rate stored. Any failure: nothing changes, no number used;
inventory rule failures come back with the line number. Supplier invoice no. normalised and unique per supplier
(cancelled excluded). Against a PO: same supplier/location, PO ORDERED/PARTIAL, no over-receipt (paid + free).
Expired stock can't be received. procurement.receive at the receiving location.

Screens (File 6): /purchase-orders list per location; editor (supplier search, product → purchasable pack, live net per line; VAT and totals from the server after save); detail with Edit/Order/Cancel (DRAFT), Cancel (ORDERED), Close (PARTIAL).

Screens (File 7): /goods-receipts list; editor standalone or against an open PO (picks supplier, pre-fills outstanding
lines: paid first, rest free; product/pack locked to the order line) + bill no./date, batch, mfg/expiry, MRP per pack;
detail with Post (confirm) / Cancel for drafts; posted shows unit cost per base unit. PO detail has "Receive goods".

"Built in Step 10: suppliers, purchase orders, goods receipts (stock in with cost/MRP). Not yet: purchase returns, payables."