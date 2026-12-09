import { Tag } from 'antd'
import { useTranslation } from 'react-i18next'
import type { DocumentStatus } from './inventoryApi'

const COLOR: Partial<Record<DocumentStatus, string>> = { SUBMITTED: 'gold', POSTED: 'green', REJECTED: 'red' }

export function DocumentStatusTag({ status }: { status?: DocumentStatus }) {
  const { t } = useTranslation()
  return status ? <Tag color={COLOR[status]}>{t(`inventory.documents.status.${status}`)}</Tag> : null
}