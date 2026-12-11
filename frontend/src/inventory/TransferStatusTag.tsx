import { Tag } from 'antd'
import { useTranslation } from 'react-i18next'
import type { TransferStatus } from './transferApi'

const COLOR: Record<TransferStatus, string> = { DRAFT: 'default', POSTED: 'green', DISPATCHED: 'blue', RECEIVED: 'green', CANCELLED: 'red' }

export function TransferStatusTag({ status }: { status?: TransferStatus }) {
  const { t } = useTranslation()
  return status ? <Tag color={COLOR[status]}>{t(`transfers.status.${status}`)}</Tag> : null
}