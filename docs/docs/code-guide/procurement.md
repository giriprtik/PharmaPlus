# Procurement module (Step 10)
ADR-022. Suppliers (File 1): shared master — /api/v1/procurement/suppliers (GET list/search q by name/code/PAN, GET one,
POST create, PUT update with version, POST activate/deactivate). procurement.read / procurement.supplier.manage, any scope.
PAN typed with spaces/dashes is stored as 9 digits; code and PAN unique (409 DUPLICATE_SUPPLIER_CODE / DUPLICATE_PAN).
Tests: SupplierIntegrationTest.