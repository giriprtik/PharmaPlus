import { Typography } from 'antd'
import { useTranslation } from 'react-i18next'
import { useMe } from '../auth/useAuth'

export function HomePage() {
  const { t } = useTranslation()
  const { data: user } = useMe()
  return (
    <>
      <Typography.Title level={2}>{t('home.welcome', { name: user?.displayName ?? user?.username ?? '' })}</Typography.Title>
      <Typography.Paragraph type="secondary">{t('home.welcomeHint')}</Typography.Paragraph>
    </>
  )
}