import type { components } from '../api/schema'

export type DocType = NonNullable<components['schemas']['SeriesView']['docType']>

export const DOC_TYPES = [
  'SALES_INVOICE', 'SALES_RETURN', 'DELIVERY_CHALLAN', 'PURCHASE_RECEIPT', 'PURCHASE_RETURN', 'STOCK_TRANSFER', 'STOCK_ADJUSTMENT', 'STOCK_OPENING', 'PURCHASE_ORDER', 'STOCK_REQUISITION',
] as const satisfies readonly DocType[]

/** Suggested prefixes when a type is picked; the admin can change them. */
export const DEFAULT_PREFIX: Record<DocType, string> = {
  SALES_INVOICE: 'SI', SALES_RETURN: 'CN', DELIVERY_CHALLAN: 'DC', PURCHASE_RECEIPT: 'GRN',
  PURCHASE_RETURN: 'PR', STOCK_TRANSFER: 'ST', STOCK_ADJUSTMENT: 'SA', STOCK_OPENING: 'OS', PURCHASE_ORDER: 'PO', STOCK_REQUISITION: 'RQ',
}

export const MAX_PATTERN_LENGTH = 40
export const MIN_WIDTH = 1
export const MAX_WIDTH = 10

export type PatternProblem =
  | 'BLANK' | 'TOO_LONG' | 'WIDTH_OUT_OF_RANGE' | 'UNKNOWN_TOKEN' | 'SEQ_COUNT' | 'FISCAL_YEAR_COUNT' | 'INVALID_CHARACTERS'

const TOKEN = /\{([A-Z_]*)\}/g

/** Same checks, same order, same reason names as the backend's NumberPattern.parse (the server still decides). */
export function patternProblem(pattern: string | undefined, width: number | undefined): PatternProblem | null {
  if (!pattern || !pattern.trim()) return 'BLANK'
  if (pattern.length > MAX_PATTERN_LENGTH) return 'TOO_LONG'
  if (width == null || width < MIN_WIDTH || width > MAX_WIDTH) return 'WIDTH_OUT_OF_RANGE'
  let seq = 0
  let fiscalYear = 0
  for (const [, name] of pattern.matchAll(TOKEN)) {
    if (name === 'SEQ') seq++
    else if (name === 'FY' || name === 'FY_SHORT') fiscalYear++
    else return 'UNKNOWN_TOKEN'
  }
  if (seq !== 1) return 'SEQ_COUNT'
  if (fiscalYear !== 1) return 'FISCAL_YEAR_COUNT'
  if (!/^[A-Z0-9./-]*$/.test(pattern.replace(TOKEN, ''))) return 'INVALID_CHARACTERS'
  return null
}

/** "SI-{FY_SHORT}-{SEQ}", 6, 2082, 1 → "SI-82/83-000001" */
export function renderNumber(pattern: string, width: number, fiscalYearStart: number, sequence: number): string {
  const two = (n: number) => String(n % 100).padStart(2, '0')
  return pattern
    .replace('{FY_SHORT}', `${two(fiscalYearStart)}/${two(fiscalYearStart + 1)}`)
    .replace('{FY}', `${fiscalYearStart}/${two(fiscalYearStart + 1)}`)
    .replace('{SEQ}', String(sequence).padStart(width, '0'))
}

/** "2083/84" → 2083 */
export function fiscalYearStart(label: string | undefined): number | undefined {
  const start = Number(label?.slice(0, 4))
  return Number.isFinite(start) && start > 0 ? start : undefined
}