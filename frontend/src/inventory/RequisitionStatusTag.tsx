import { Tag } from 'antd'
import { useTranslation } from 'react-i18next'
import type { RequisitionStatus } from './requisitionApi'

const COLOR: Record<RequisitionStatus, string> = { OPEN: 'blue', PARTIAL: 'gold', FILLED: 'green', CANCELLED: 'red' }

export function RequisitionStatusTag({ status }: { status?: RequisitionStatus }) {
  const { t } = useTranslation()
  return status ? <Tag color={COLOR[status]}>{t(`requisitions.status.${status}`)}</Tag> : null
}