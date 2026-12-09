import { Tag } from 'antd'
import { useTranslation } from 'react-i18next'

export function ActiveTag({ active }: { active?: boolean }) {
  const { t } = useTranslation()
  return active ? <Tag color="success">{t('catalog.active')}</Tag> : <Tag>{t('catalog.inactive')}</Tag>
}