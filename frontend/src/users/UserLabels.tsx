import { Space, Tag } from 'antd'
import { useTranslation } from 'react-i18next'
import { type GrantView, isRoleCode, type UserSummary } from './types'

export function RoleLabel({ code }: { code?: string }) {
  const { t } = useTranslation()
  return <>{isRoleCode(code) ? t(`users.roles.${code}`) : code}</>
}

export function ScopeLabel({ grant }: { grant: GrantView }) {
  const { t } = useTranslation()
  const level = grant.scope?.level
  if (!level || level === 'GLOBAL') return <>{t('users.scope.levels.GLOBAL')}</>
  return <>{grant.scopeName ?? `${t(`users.scope.levels.${level}`)} #${grant.scope?.id}`}</>
}

export function UserStatusTags({ user }: { user: UserSummary }) {
  const { t } = useTranslation()
  return (
    <Space size={4} wrap>
      {user.active ? <Tag color="success">{t('users.status.active')}</Tag> : <Tag>{t('users.status.inactive')}</Tag>}
      {user.locked && <Tag color="error">{t('users.status.locked')}</Tag>}
      {user.mustChangePassword && <Tag color="warning">{t('users.status.mustChange')}</Tag>}
    </Space>
  )
}