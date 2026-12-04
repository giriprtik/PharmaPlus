# Catalog module (`np.pharmaplus.catalog`)
Products and their masters, shared by all companies (ADR-020).

## `V015__catalog.sql` (Step 8, File 1)
Tables: `unit_of_measure` "generic units (tablet, capsule, piece, pair, roll, ml, g, piece, roll, pair, lozenge, diaper, pad …), `product_category` (tree) + starter categories (one per item group)".,
`manufacturer`, `generic`, `product`, `product_ingredient`, `pack_unit`, `barcode`.
| Rule (database) | Constraint |
| --- | --- |
| kind ∈ 8 kinds; dosage form only for medicines/supplements | `ck_product_kind`, `ck_product_dosage_form_kind` |
| prescription / controlled class only on medicines | `ck_product_medicine_only` |
| every product batch-tracked; expiry tracking on by default | `expiry_tracked DEFAULT 1` |
| exactly one base pack, quantity 1; whole-number packs; one default sale / purchase pack | `uq_pack_unit_one_base`, `ck_pack_unit_base_is_one`, `ck_pack_unit_base_qty`, filtered uniques |
| barcodes unique installation-wide, A–Z 0–9 | `uq_barcode_code`, `ck_barcode_code` |
| masters never deleted | `DENY DELETE` (units, categories, manufacturers, generics, products, packs) |
Permissions: `catalog.read` (SYSTEM_ADMIN, OWNER, BRANCH_MANAGER, STAFF, CASHIER), `catalog.manage` (SYSTEM_ADMIN, OWNER; GLOBAL).
- [ ] A new kind / dosage form / strength unit needs a migration extending its CHECK, plus the Java enum (File 2).
Tests: `CatalogSchemaIntegrationTest`.