import { Alert } from 'antd'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../api/errors'
import { errorMessageKey } from '../api/errorMessage'
import en from '../i18n/en'

type Violation = keyof typeof en.transfers.violations
interface Body { violations?: string[]; lines?: { line: number; code: string }[] }

export function TransferProblem({ error }: { error: unknown }) {
  const { t } = useTranslation()
  if (!error) return null
  const known = Object.keys(en.transfers.violations)
  const label = (c: string) => (known.includes(c) ? t(`transfers.violations.${c as Violation}`) : c)
  const b: Body = error instanceof ApiError ? (error.problem as unknown as Body) : {}
  const items = b.lines?.length
    ? b.lines.map((l) => (l.line > 0 ? t('transfers.lineProblem', { line: l.line, problem: label(l.code) }) : label(l.code)))
    : (b.violations ?? []).map(label)
  return (
    <Alert type="error" showIcon style={{ marginBottom: 16 }} message={t(errorMessageKey(error))}
      description={items.length ? <ul style={{ margin: 0, paddingLeft: 18 }}>{items.map((i) => <li key={i}>{i}</li>)}</ul> : undefined} />
  )
}