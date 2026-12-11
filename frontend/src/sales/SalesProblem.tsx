import { Alert } from 'antd'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../api/errors'
import { errorMessageKey } from '../api/errorMessage'
import { useViolationLabel } from './violations'

interface Body { lines?: { line: number; code: string }[]; violations?: string[]; shortages?: { line: number; available: number }[] }

/** A refused complete: the message, then what is wrong where (line 0 = the whole sale). */
export function SalesProblem({ error }: { error: unknown }) {
  const { t } = useTranslation()
  const label = useViolationLabel()
  if (!error) return null
  const b: Body = error instanceof ApiError ? (error.problem as unknown as Body) : {}
  const items = [
    ...(b.lines?.length
      ? b.lines.map((l) => (l.line > 0 ? t('sales.lineProblem', { line: l.line, problem: label(l.code) }) : label(l.code)))
      : (b.violations ?? []).map(label)),
    ...(b.shortages ?? []).map((s) => t('sales.available', { line: s.line, available: s.available })),
  ]
  return (
    <Alert type="error" showIcon style={{ marginBottom: 16 }} message={t(errorMessageKey(error))}
      description={items.length ? <ul style={{ margin: 0, paddingLeft: 18 }}>{items.map((i) => <li key={i}>{i}</li>)}</ul> : undefined} />
  )
}