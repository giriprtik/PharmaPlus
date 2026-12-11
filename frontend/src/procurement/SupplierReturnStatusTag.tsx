import { Tag } from 'antd'
import { useTranslation } from 'react-i18next'
import type { SupplierReturnStatus } from './procurementApi'

const COLOR: Record<SupplierReturnStatus, string> = { DRAFT: 'default', POSTED: 'green', CANCELLED: 'red' }

export function SupplierReturnStatusTag({ status }: { status?: SupplierReturnStatus }) {
  const { t } = useTranslation()
  if (!status) return null
  return <Tag color={COLOR[status]}>{t(`supplierReturns.status.${status}`)}</Tag>
}