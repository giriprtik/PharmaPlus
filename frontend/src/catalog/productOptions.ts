import type { ProductView } from './catalogApi'

export type ProductKind = NonNullable<ProductView['kind']>
export type DosageForm = NonNullable<ProductView['dosageForm']>
export type ControlledClass = NonNullable<ProductView['controlledClass']>
export type VatCategory = NonNullable<ProductView['vatCategory']>
export type StrengthUnit = NonNullable<NonNullable<ProductView['ingredients']>[number]['strengthUnit']>

export const KINDS: ProductKind[] = ['MEDICINE', 'SUPPLEMENT', 'MEDICAL_DEVICE', 'MEDICAL_SUPPLY', 'PERSONAL_CARE',
  'COSMETIC', 'BABY_CARE', 'GENERAL']
export const DOSAGE_FORMS: DosageForm[] = ['TABLET', 'CAPSULE', 'SYRUP', 'SUSPENSION', 'POWDER', 'GRANULES', 'SACHET',
  'LOZENGE', 'INJECTION', 'INFUSION', 'DROPS', 'CREAM', 'OINTMENT', 'GEL', 'LOTION', 'SPRAY', 'INHALER', 'SUPPOSITORY',
  'PATCH', 'SOLUTION', 'OTHER']
export const CONTROLLED: ControlledClass[] = ['NONE', 'PSYCHOTROPIC', 'NARCOTIC']
export const VAT: VatCategory[] = ['EXEMPT', 'STANDARD']
export const STRENGTH_UNITS: Record<StrengthUnit, string> = {
  MG: 'mg', MCG: 'mcg', G: 'g', ML: 'ml', IU: 'IU', PERCENT: '%', MG_PER_ML: 'mg/ml',
}

/** Mirrors ProductKind.hasComposition() on the server. */
export const hasComposition = (kind?: ProductKind) => kind === 'MEDICINE' || kind === 'SUPPLEMENT'

/** TABLET → Tablet, SUPPOSITORY → Suppository (dosage forms are many and self-explanatory). */
export const humanize = (code: string) => code.charAt(0) + code.slice(1).toLowerCase().replace(/_/g, ' ')

/** Rule codes the server can return in `violations` (ProductRules + ProductChangeRules + CustomFieldRules). */
export const VIOLATIONS = ['CODE_INVALID', 'NAME_REQUIRED', 'KIND_REQUIRED', 'BASE_UNIT_REQUIRED', 'VAT_CATEGORY_REQUIRED',
  'COMPOSITION_REQUIRED', 'COMPOSITION_NOT_ALLOWED', 'DOSAGE_FORM_NOT_ALLOWED', 'MEDICINE_ONLY_FLAG',
  'CONTROLLED_NEEDS_PRESCRIPTION', 'DUPLICATE_INGREDIENT', 'STRENGTH_INCOMPLETE', 'NO_BASE_PACK', 'MULTIPLE_BASE_PACKS',
  'BASE_PACK_NOT_ONE', 'PACK_NAME_REQUIRED', 'PACK_QTY_INVALID', 'DUPLICATE_PACK_NAME', 'NO_SELLABLE_PACK',
  'NO_PURCHASABLE_PACK', 'DEFAULT_SALE_COUNT', 'DEFAULT_PURCHASE_COUNT', 'DEFAULT_NOT_USABLE', 'BARCODE_INVALID',
  'DUPLICATE_BARCODE', 'CODE_IMMUTABLE', 'BASE_UNIT_IMMUTABLE', 'UNKNOWN_PACK', 'PACK_MISSING', 'PACK_QTY_IMMUTABLE',
  'BASE_PACK_CHANGED', 'CUSTOM_FIELD_INVALID'] as const
export type Violation = (typeof VIOLATIONS)[number]
export const isViolation = (v: unknown): v is Violation => (VIOLATIONS as readonly unknown[]).includes(v)

export const FIELD_ERRORS = ['UNKNOWN_FIELD', 'REQUIRED', 'TOO_LONG', 'NOT_A_NUMBER', 'NOT_A_BOOLEAN', 'NOT_A_DATE',
  'NOT_AN_OPTION'] as const
export type FieldError = (typeof FIELD_ERRORS)[number]
export const isFieldError = (v: unknown): v is FieldError => (FIELD_ERRORS as readonly unknown[]).includes(v)