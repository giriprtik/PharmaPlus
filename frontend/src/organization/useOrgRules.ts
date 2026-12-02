import type { FormRule } from 'antd'
import { useTranslation } from 'react-i18next'

/** Browser-side checks that mirror the backend (Text.CODE_INPUT_REGEX, PAN = 9 digits). The backend still validates. */
export function useOrgRules() {
  const { t } = useTranslation()
  return {
    required: { required: true, whitespace: true, message: t('org.validation.required') } satisfies FormRule,
    code: { pattern: /^\s*[A-Za-z0-9_-]{2,20}\s*$/, message: t('org.validation.code') } satisfies FormRule,
    pan: { pattern: /^\d{9}$/, message: t('org.validation.pan') } satisfies FormRule,
    email: { type: 'email', message: t('org.validation.email') } satisfies FormRule,
  }
}