import { useTranslation } from 'react-i18next'
import en from '../i18n/en'

type Violation = keyof typeof en.sales.violations
const KNOWN = Object.keys(en.sales.violations)

/** Violation code → message; unknown codes show as-is. */
export function useViolationLabel() {
  const { t } = useTranslation()
  return (code: string) => (KNOWN.includes(code) ? t(`sales.violations.${code as Violation}`) : code)
}