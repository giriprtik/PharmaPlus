# ADR-015: Tax registration type, product tax categories, automatic invoice type

**Status:** Proposed, pending Q15 (Rule 17 limit, buyer-detail rules) and Q21 (MRP VAT-inclusive?)

## Decision (structure, already safe)
- Company setting `tax.registration-type`: `PAN_ONLY` | `VAT_REGISTERED`.
- Product `tax_category`: `EXEMPT` | `STANDARD` | `ZERO_RATED_EXPORT` (extendable for excise/HST); the VAT
  rate is a setting, not a constant. Defaults by product type, editable by the customer's accountant.
- Invoice type chosen automatically at checkout:
  - `PAN_ONLY` → **Invoice** (Annex 6, income-tax-only format), no VAT anywhere.
  - `VAT_REGISTERED` → **Tax Invoice** or **Abbreviated Tax Invoice** by the confirmed Rule 17 criteria.
- One shared catalog behaves correctly for both registration types.

## Not decided (needs primary source)
- Abbreviated invoice limit: setting `billing.abbreviated-invoice-limit`, **no default until confirmed**.
- Which buyer details are mandatory on a full tax invoice. **Never block a sale for a missing buyer PAN** unless
  the rule requires it and the buyer is registered.
- Whether MRP includes VAT (affects VAT back-calculation and rounding, F23).