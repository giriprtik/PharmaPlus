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

## Domain (Step 8, File 2)
Enums (`catalog.api`): `ProductKind` (+ `hasComposition()`), `DosageForm`, `VatCategory`, `ControlledClass`, `StrengthUnit`,
`CatalogErrors`. Entities (`catalog.internal`): `UnitOfMeasure`, `ProductCategory`, `Manufacturer`, `Generic`, and the
aggregate `Product` → `ProductIngredient` (replaced on edit) + `PackUnit` (never deleted) → `Barcode` (replaced on edit).
Other masters are referenced by id.

### `ProductRules` (pure; all violations at once → 422 `PRODUCT_RULES_VIOLATED`, details `violations`)
| Rule | Code |
| --- | --- |
| code `[A-Z0-9-]{2,30}` (normalised), name, kind, base unit, VAT category | `CODE_INVALID`, `NAME_REQUIRED`, `KIND_REQUIRED`, `BASE_UNIT_REQUIRED`, `VAT_CATEGORY_REQUIRED` |
| MEDICINE needs composition; only medicines/supplements may have composition or dosage form | `COMPOSITION_REQUIRED`, `COMPOSITION_NOT_ALLOWED`, `DOSAGE_FORM_NOT_ALLOWED` |
| prescription / controlled only on MEDICINE; controlled → prescription | `MEDICINE_ONLY_FLAG`, `CONTROLLED_NEEDS_PRESCRIPTION` |
| ingredient generic once; strength value + unit together, > 0 | `DUPLICATE_INGREDIENT`, `STRENGTH_INCOMPLETE` |
| exactly one active base pack = 1 (never retired); whole-number packs ≥ 1; unique names | `NO_BASE_PACK`, `MULTIPLE_BASE_PACKS`, `BASE_PACK_NOT_ONE`, `PACK_QTY_INVALID`, `DUPLICATE_PACK_NAME`, `PACK_NAME_REQUIRED` |
| ≥ 1 sellable and ≥ 1 purchasable; exactly one default of each, and usable | `NO_SELLABLE_PACK`, `NO_PURCHASABLE_PACK`, `DEFAULT_SALE_COUNT`, `DEFAULT_PURCHASE_COUNT`, `DEFAULT_NOT_USABLE` |
| barcodes A–Z 0–9, 4–50 (spaces removed), unique within the product | `BARCODE_INVALID`, `DUPLICATE_BARCODE` |
Uniqueness **across** products (code, barcode) is the service's job (File 4) + the database.
`PackBreakdown`: base quantity → packs, largest first (display).
- [ ] A new rule → a code here + a row in this table + a test in `ProductRulesTest`; the frontend shows it by code (File 7).
Tests: `ProductRulesTest`, `PackBreakdownTest`, `CatalogSchemaIntegrationTest.everyJavaEnumValueIsAcceptedByTheDatabase`.

## Master-data API (Step 8, File 3) — `/api/v1/catalog`
| Resource | GET | POST | PUT `/{id}` | POST `/{id}/activate`, `/deactivate` |
| --- | --- | --- | --- | --- |
| `units` | list (`?active=`) | `{code, name}` | `{name, version}` | ✓ |
| `categories` | flat list (`?active=`), client builds the tree | `{parentId, code, name}` | `{parentId, name, version}` (move + rename) | ✓ |
| `manufacturers` | search `?q=&active=&page=&size=` → `{items, page, size, total}`; `/{id}` | `{code, name, country}` | `{name, country, version}` | ✓ |
| `generics` | as manufacturers | `{code, name}` | `{name, version}` | ✓ |
- GET → `catalog.read`, everything else → `catalog.manage`, both in **any** scope (C15); other `/catalog` URLs → 403.
- Codes: trimmed, upper-cased, never change. Categories/manufacturers/generics `A-Z 0-9 -`, 2–30; units `A-Z 0-9 _`, 1–20
  (enum style, `ck_unit_of_measure_code`). The API rule must match each table's CHECK, or a bad code becomes a 500.
- Search: name or code contains `q`; `%`, `_`, `[` match literally. Sort fixed: name, id. Size ≤ 100.
- Errors: `INVALID_CODE` 422, `DUPLICATE_CODE`/`DUPLICATE_NAME` 409 (`field`), `CATALOG_ENTRY_NOT_FOUND` 404,
  `REFERENCE_NOT_FOUND` 422 (`field`), `CATEGORY_TREE_INVALID` 422 (`reason`: TOO_DEEP, CYCLE, PARENT_INACTIVE,
  HAS_ACTIVE_CHILDREN), stale version 409, missing field 400.
- Audit: `CATALOG_ENTRY_CREATED/UPDATED/ACTIVATED/DEACTIVATED`, entity type = class name, before/after on create/update.
  Activate/deactivate are idempotent: no change, no entry.
Tests: `CategoryTreeTest`, `SearchTextTest`, `CatalogMastersIntegrationTest`.

Names unique, case-insensitive (DB collation): units, manufacturers, generics globally; categories among siblings.
The service checks first (409); V015 `uq_generic_name` and V016 constraints are the race backstop.

## Product API (Step 8, File 4) — `/api/v1/catalog/products`
- `GET ?q=&kind=&categoryId=&genericId=&active=&page=&size=` → `{items: ProductSummary[], page, size, total}`.
  `q` = code/name/local name contains; `categoryId` includes sub-categories; `genericId` = products containing it.
- `GET /{id}` → `ProductView` (with category/manufacturer/unit/generic names, packs sorted by size, barcodes).
- `POST` / `PUT /{id}` → whole aggregate (`ProductRequest`); `POST /{id}/activate|deactivate`.
- Errors: 422 `PRODUCT_RULES_VIOLATED` (`violations`: `ProductRules` codes + `CODE_IMMUTABLE`, `BASE_UNIT_IMMUTABLE`,
  `UNKNOWN_PACK`, `PACK_MISSING`, `PACK_QTY_IMMUTABLE`, `BASE_PACK_CHANGED`), 422 `REFERENCE_NOT_FOUND` (`field`, e.g.
  `ingredients[0].genericId`), 409 `DUPLICATE_PRODUCT_CODE` (`code`), 409 `DUPLICATE_BARCODE` (`barcode`), stale version 409.
- References: new ones must be active; ones already on the product may be inactive (C16).
- Write: two phases (free uniques → flush → apply) because Hibernate's own write order breaks unique indexes on
  swaps/moves; `PESSIMISTIC_FORCE_INCREMENT` so pack-only edits still bump the product version.
- Limits: 20 ingredients, 10 packs, 20 barcodes per pack.
Tests: `ProductChangeRulesTest`, `ProductsIntegrationTest`.

## Barcode lookup (Step 8, File 5) — `GET /api/v1/catalog/barcodes/{code}`
- `catalog.read` (any scope; cashiers). Normalised like storage (spaces removed, upper-case).
- → `BarcodeMatch`: product (id, code, names, kind, strength, base unit, Rx/controlled, expiry tracking, active) + the
  **pack** the barcode belongs to (id, name, base qty, sellable, active) + `saleable` (product active ∧ pack active ∧ sellable).
- Unknown or malformed → 404 `BARCODE_NOT_FOUND` (malformed never reaches the database). Inactive → found, `saleable=false`.
- POS rule (Step 10): sell the returned pack (`packId`, `packBaseQty`), never assume the base unit; refuse when not saleable.
Tests: 3 in `ProductsIntegrationTest`.

## Custom fields (Step 8, File 6) — V017
- Definitions: `/api/v1/catalog/custom-fields` (list `?active=`, POST, PUT `/{id}`, activate/deactivate).
  Code `A-Z 0-9 _` 2–40 (fixed), name unique, type fixed (TEXT, NUMBER, BOOLEAN, DATE, SELECT), options SELECT-only,
  1–30, grow-only (add/reorder; removing → 422 `CUSTOM_FIELD_DEFINITION_INVALID` reason `OPTION_REMOVED`).
- Values: `customFields: {CODE: value}` on the product request/response. Canonical storage: number plain (≤ 1e15,
  ≤ 6 decimals), `true`/`false`, ISO AD date, option text as defined, text ≤ 500. Blank = no value.
- Errors join the product 422: violation `CUSTOM_FIELD_INVALID` + details `customFields: {CODE: reason}`
  (UNKNOWN_FIELD, REQUIRED, TOO_LONG, NOT_A_NUMBER, NOT_A_BOOLEAN, NOT_A_DATE, NOT_AN_OPTION).
- Required applies while active; inactive fields' values are kept (not sent, not deleted).
Tests: `CustomFieldRulesTest`, 3 in `ProductsIntegrationTest`.

Things to watch out for
Hibernate writes rows in its own order: inserts first, then updates, then deletes. A barcode moving from Strip to Box (insert before delete), a default moving between packs, or a chain rename all violate a unique index halfway through, even though the end state is valid. The update therefore runs in two phases: phase 1 frees names, defaults, barcodes and removed ingredients, then flushes; phase 2 writes the new state. The update test exercises all three cases at once.
Editing only a pack doesn't change the product's version. Packs and barcodes are separate rows on the inverse side, so Hibernate wouldn't bump product.version, and two admins editing packs at once would overwrite each other silently. PESSIMISTIC_FORCE_INCREMENT bumps the version and holds the product row until commit.
Pack sizes are history (C18). Step 9 stores stock in base units. Changing a pack's size would make "3 Strips" in an old purchase mean something else. Deactivate and add instead.
Barcodes have no history of their own. They're replaced on edit, and the audit snapshot keeps the before and after lists.
Search by category includes sub-categories, so "Medicines" finds products in "Medicines → Analgesics". The tree is loaded once per search, which is fine for a few hundred categories.
List limits: 20 ingredients, 10 packs and 20 barcodes per pack. That keeps the barcode IN (...) well below SQL Server's 2,100-parameter limit, and caps what one request can do.
Search runs on the server. Manufacturers and generics will grow into the thousands, so the table pages through the API (q, page). keepPreviousData stops the table from flashing empty between pages.
Units have no paging. There are tens of them, and the product editor (7c) needs them all for its picker.
One invalidation covers the catalogue. Every change refreshes all ['catalog', …] queries. The lists are small, and product screens show these names, so a stale name never lingers.
The UI doesn't reimplement code rules. It shows the help text, and the server's 422 shows up in the dialog. One rule in one place, the lesson from the unit-code mismatch.