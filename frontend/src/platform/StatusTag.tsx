import { Tag } from 'antd'
import { useTranslation } from 'react-i18next'
import type { CalendarStatus } from './types'

const COLORS: Record<CalendarStatus, string> = { OFFICIAL: 'success', PUBLISHED_SOURCES: 'warning', PROJECTED: 'default' }

export function CalendarStatusTag({ status }: { status?: CalendarStatus }) {
  const { t } = useTranslation()
  return status ? <Tag color={COLORS[status]}>{t(`platform.calendarStatus.${status}`)}</Tag> : null
}