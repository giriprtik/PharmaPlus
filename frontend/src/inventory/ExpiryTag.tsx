import { Space, Tag, Typography } from 'antd'
import { useTranslation } from 'react-i18next'
import type { ExpiryState } from './inventoryApi'

const COLOR: Partial<Record<ExpiryState, string>> = { NEAR_EXPIRY: 'orange', EXPIRED: 'red' }

/** Expiry date with a tag only when it needs attention. */
export function ExpiryTag({ date, state }: { date?: string | null; state?: ExpiryState | null }) {
  const { t } = useTranslation()
  if (!date) return <Typography.Text type="secondary">{t('inventory.expiry.NONE')}</Typography.Text>
  return (
    <Space size={4}>
      <span>{date}</span>
      {state && COLOR[state] ? <Tag color={COLOR[state]}>{t(`inventory.expiry.${state}`)}</Tag> : null}
    </Space>
  )
}