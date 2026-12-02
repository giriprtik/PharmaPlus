import { Tag } from 'antd'
import { useTranslation } from 'react-i18next'

export function StatusTag({ active }: { active?: boolean }) {
  const { t } = useTranslation()
  return active ? <Tag color="success">{t('org.status.active')}</Tag> : <Tag>{t('org.status.inactive')}</Tag>
}