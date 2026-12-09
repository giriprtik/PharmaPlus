import { Tag } from 'antd'
import { useTranslation } from 'react-i18next'
import type { OrderStatus } from './procurementApi'

const COLOR: Partial<Record<OrderStatus, string>> = { ORDERED: 'blue', PARTIAL: 'gold', RECEIVED: 'green', CANCELLED: 'red' }

export function OrderStatusTag({ status }: { status?: OrderStatus }) {
  const { t } = useTranslation()
  return status ? <Tag color={COLOR[status]}>{t(`purchaseOrders.status.${status}`)}</Tag> : null
}