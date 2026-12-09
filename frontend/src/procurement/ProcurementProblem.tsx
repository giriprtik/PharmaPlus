import { Alert } from 'antd'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../api/errors'
import { errorMessageKey } from '../api/errorMessage'
import en from '../i18n/en'

type Violation = keyof typeof en.procurement.violations

interface Problem { violations?: string[]; lines?: { line: number; code: string }[] }

/** Error message + what is wrong on which line (line 0 = the header). Unknown codes show as-is. */
export function ProcurementProblem({ error }: { error: unknown }) {
  const { t } = useTranslation()
  if (!error) return null
  const known = Object.keys(en.procurement.violations)
  const label = (code: string) => (known.includes(code) ? t(`procurement.violations.${code as Violation}`) : code)
  const p: Problem = error instanceof ApiError ? (error.problem as unknown as Problem) : {}
  const items = p.lines?.length
    ? p.lines.map((l) => (l.line > 0 ? t('procurement.lineProblem', { line: l.line, problem: label(l.code) }) : label(l.code)))
    : (p.violations ?? []).map(label)
  return (
    <Alert type="error" showIcon style={{ marginBottom: 16 }} message={t(errorMessageKey(error))}
      description={items.length ? <ul style={{ margin: 0, paddingLeft: 18 }}>{items.map((i) => <li key={i}>{i}</li>)}</ul> : undefined} />
  )
}