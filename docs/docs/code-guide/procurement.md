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