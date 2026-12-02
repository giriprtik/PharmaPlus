import { Result } from 'antd'
import type { ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { type PermissionCode, can } from './permissions'
import { useMe } from './useAuth'

/** Page guard for URLs typed or bookmarked directly. UI only: the backend enforces the real rule. */
export function RequirePermission({ permission, children }: { permission: PermissionCode; children: ReactNode }) {
  const { t } = useTranslation()
  const { data: user } = useMe()
  return can(user, permission) ? children : <Result status="403" title={t('errors.accessDenied')} />
}