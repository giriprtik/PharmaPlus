import { Tooltip, Typography } from 'antd'
import { useTranslation } from 'react-i18next'
import { formatAd, formatBsLong } from './bsDate'
import { useCalendarToday } from './platformApi'

/** "Mangsir 17, 2083 · FY 2083/84" with the AD date on hover. */
export function TodayBadge() {
  const { t } = useTranslation()
  const { data } = useCalendarToday()
  if (!data?.bs) return null
  return (
    <Tooltip title={formatAd(data.ad)}>
      <Typography.Text type="secondary">
        {formatBsLong(data.bs, t)} · {t('platform.fiscalYear', { label: data.fiscalYear })}
      </Typography.Text>
    </Tooltip>
  )
}