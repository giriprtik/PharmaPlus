import { Tag } from 'antd'
import { useTranslation } from 'react-i18next'
import type { ReceiptStatus } from './procurementApi'

const COLOR: Partial<Record<ReceiptStatus, string>> = { POSTED: 'green', CANCELLED: 'red' }

export function ReceiptStatusTag({ status }: { status?: ReceiptStatus }) {
  const { t } = useTranslation()
  return status ? <Tag color={COLOR[status]}>{t(`goodsReceipts.status.${status}`)}</Tag> : null
}