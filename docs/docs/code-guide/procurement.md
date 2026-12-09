# Procurement module (Step 10)
ADR-022. Suppliers (File 1): shared master — /api/v1/procurement/suppliers (GET list/search q by name/code/PAN, GET one,
POST create, PUT update with version, POST activate/deactivate). procurement.read / procurement.supplier.manage, any scope.
PAN typed with spaces/dashes is stored as 9 digits; code and PAN unique (409 DUPLICATE_SUPPLIER_CODE / DUPLICATE_PAN).
Tests: SupplierIntegrationTest.

## Line math (File 2) — PurchaseLineMath, ADR-022 P2–P4
Lines are in packs: gross = qty×rate, discount%, net, VAT (vatable only, on net; free qty none), total.
Stock receives (qty+free)×packSize base units at unitCost = net ÷ base units (4 dp, no VAT).
Each step rounds half-up to the paisa; document totals add rounded lines. VAT rate: setting tax.vat.rate-percent (13), stored per line.