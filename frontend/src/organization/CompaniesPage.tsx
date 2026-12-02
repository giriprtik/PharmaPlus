import { Typography } from 'antd'
import { useTranslation } from 'react-i18next'

export function CompaniesPage() {
  const { t } = useTranslation()
  return (
    <>
      <Typography.Title level={2}>{t('companies.title')}</Typography.Title>
      <Typography.Paragraph type="secondary">{t('companies.comingSoon')}</Typography.Paragraph>
    </>
  )
}