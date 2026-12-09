import { Alert } from 'antd'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../api/errors'
import { errorMessageKey } from '../api/errorMessage'

const VIOLATIONS = ['NO_LINES', 'TOO_MANY_LINES', 'PRODUCT_REQUIRED', 'PRODUCT_NOT_FOUND', 'PRODUCT_INACTIVE',
  'DIRECTION_REQUIRED', 'QTY_REQUIRED', 'QTY_INVALID', 'OPENING_MUST_BE_IN', 'OPENING_HAS_NO_REASON',
  'OPENING_USES_BATCH_NO', 'OPENING_CLOSED', 'ADJUSTMENT_NEEDS_BATCH', 'ADJUSTMENT_HAS_NO_BATCH_DETAILS',
  'BATCH_NOT_FOR_PRODUCT', 'REASON_REQUIRED', 'REASON_DIRECTION_MISMATCH', 'NOTE_REQUIRED', 'NOTE_TOO_LONG',
  'DUPLICATE_LINE', 'BATCH_NO_REQUIRED', 'BATCH_NO_INVALID', 'BATCH_NO_RESERVED', 'EXPIRY_REQUIRED',
  'EXPIRY_NOT_TRACKED', 'DATES_OUT_OF_ORDER', 'EXPIRY_MISMATCH', 'BATCH_NOT_ISSUABLE', 'REJECT_REASON_REQUIRED',
  'VERSION_REQUIRED', 'TYPE_REQUIRED'] as const
type Violation = (typeof VIOLATIONS)[number]

interface InventoryProblem { violations?: string[]; lines?: { line: number; code: string }[] }

/** The error message, plus what is wrong and on which line (details.lines / details.violations). */
export function ProblemAlert({ error }: { error: unknown }) {
  const { t } = useTranslation()
  if (!error) return null
  const label = (code: string) =>
    (VIOLATIONS as readonly string[]).includes(code) ? t(`inventory.violations.${code as Violation}`) : code
  const problem: InventoryProblem = error instanceof ApiError ? (error.problem as unknown as InventoryProblem) : {}
  const items = problem.lines?.length
    ? problem.lines.map((l) => (l.line > 0 ? t('inventory.documents.lineProblem', { line: l.line, problem: label(l.code) }) : label(l.code)))
    : (problem.violations ?? []).map(label)
  return (
    <Alert type="error" showIcon style={{ marginBottom: 16 }} message={t(errorMessageKey(error))}
      description={items.length ? <ul style={{ margin: 0, paddingLeft: 18 }}>{items.map((i) => <li key={i}>{i}</li>)}</ul> : undefined} />
  )
}