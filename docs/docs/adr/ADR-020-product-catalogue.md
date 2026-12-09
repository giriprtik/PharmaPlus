# ADR-020: Product catalogue

**Status:** Accepted · **Date:** 2026-12-04 · **Related:** ADR-012, ADR-013, ADR-015, ADR-018, F24, Q-CAT-1…4

## Context
A pharmacy stocks medicines and much more: syringes, bandages, gloves, diapers, supplements, cosmetics, baby food,
devices. Stock, purchases, POS and invoices all build on the product list, so its shape is hard to change later.
One installation serves one customer, who may run several companies (distributor + retail).

## Decisions
| # | Decision | Why |
| --- | --- | --- |
| C1 | **One catalogue per installation**, shared by all companies; codes and barcodes unique installation-wide | companies differ in stock and prices, not in what an item is |
| C2 | **Product kind** (fixed): MEDICINE, SUPPLEMENT, MEDICAL_DEVICE, MEDICAL_SUPPLY, PERSONAL_CARE, COSMETIC, BABY_CARE, GENERAL | the kind decides rules (composition, prescription, controlled class, dosage form) |
| C3 | **Category tree** (user-defined, ≤ 3 levels) for browsing and reports, separate from kind | kind = rules, category = where it's listed |
| C4 | Composition (generics + strength) for medicines; optional for supplements; none for other kinds | a diaper has no active ingredient |
| C5 | Prescription-only and controlled class only on MEDICINE (database CHECK) | no "narcotic bandage" |
| C6 | **Every product is stock- and batch-tracked**; only the expiry date can be off per product (`expiry_tracked`, default on) | recalls and counts work for every item; a thermometer has a lot number but no expiry |
| C7 | "Units of measure are a master table seeded with generic counting/measuring units only (tablet, capsule, piece, pair, sachet, vial, ampoule, bottle, tube, roll, kit, dose, ml, l, g, kg, metre). Item names count in PIECE; pack names are pack units; admins add a unit only when truly missing. Stock is counted in the product's base unit."
| C8 | **Pack units** convert to the base unit by a **whole number**; exactly one base pack (= 1); sellable / purchasable flags; one default sale and one default purchase pack (filtered unique indexes) | "Box = 10 strips = 100 tablets" is exact; scanning a box sells 100 |
| C9 | **Barcodes point to a pack**, several per pack, unique installation-wide | scanning gives product *and* quantity |
| C10 | No hard deletes of masters (products, packs, generics, manufacturers, categories, units): `DENY DELETE`, deactivate instead. Composition rows and barcodes are replaced inside a product edit (audited) | stock history and documents keep pointing at real rows |
| C11 | `catalog.read`: everyone who handles stock; `catalog.manage`: SYSTEM_ADMIN + OWNER at **GLOBAL** | the catalogue serves all companies |
| C12 | VAT category per product (EXEMPT / STANDARD); the rate comes from tax rules (later) | Q-CAT-1 decides defaults per kind |
| C13 | Bulk import later (import tools, 13+) | format known once a real list exists |
"A starter category per item group is seeded (top level); categories are where the catalogue grows."
C15: catalogue permissions count in any scope. The catalogue is shared, not owned by a company, so the cashier's catalog.read granted at company level is enough to read it. Settings needed GLOBAL; the catalogue doesn't.
C16: deactivating only hides an item from pickers. Existing products that use it keep working. Nothing cascades, and nothing is deleted.
C17: category tree rules. At most 3 levels and no cycles. A category can't be deactivated while it has active children, and can't be activated under an inactive parent. Names are unique among siblings.
- **C15 Permissions in any scope.** The catalogue is shared, so `catalog.read`/`catalog.manage` count at any scope
  (a cashier's company-level `catalog.read` is enough). Contrast: settings require GLOBAL.
- **C16 Deactivate = hide from pickers.** Products already using an inactive unit/category/manufacturer/generic keep
  working; nothing cascades, nothing is deleted.
- **C17 Category tree.** ≤ 3 levels, no cycles, names unique among siblings; no deactivation with active children;
  no activation under an inactive parent.
  C18: what can't change after creation. A product's code and base unit, and every existing pack's size and base flag, are fixed. Stock, prices and history from Step 9 onward are stored in base units, so changing "Strip = 10" to "Strip = 15" would silently rewrite every past quantity. To change a pack, deactivate it and add a new one.
C19: an update is the full picture. Every existing pack must be in the request, active or not, because packs are never deleted. Composition and barcodes are replaced by whatever the request says.

- **C18 Fixed after creation.** Product code, base unit, and each existing pack's size and base flag never change
  (stock and history are in base units from Step 9). To change a pack: deactivate it, add a new one.
- **C19 Updates send the whole aggregate.** Every existing pack must be listed (active or not; packs are never deleted).
  Composition and barcodes are replaced by the request. One request → one audit entry with before/after.

  C20:
  Five types: TEXT, NUMBER, BOOLEAN, DATE, SELECT. Values are stored as canonical text: 12.5, true, 2026-12-04 and the option exactly as defined. DATE is stored in AD; the UI shows BS through the calendar (Step 7).
The definition is shared like the catalogue (catalog.manage). Its code and type never change. SELECT options can be added or reordered, but not removed or renamed, because products already store them. To retire a field, deactivate it.
Values travel with the product aggregate as customFields: {CODE: value}, validated together with the other rules (C19). A blank value means "no value".
Required applies only while the field is active. Adding a required field later means an old product must be given a value at its next edit, and the UI will show the missing field.
Inactive fields' values are kept. They aren't in the request, but they aren't deleted either. Reactivating a field brings its values back.

**Status:** Accepted (Step 8, Dec 2026). Decisions C1–C20 are implemented and tested.