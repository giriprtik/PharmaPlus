import { Alert } from 'antd'
import { useTranslation } from 'react-i18next'
import { formatAd } from './bsDate'
import { useCalendarReadiness } from './platformApi'
import { Link } from 'react-router'

/** Shown on every page to calendar admins when the BS calendar needs attention (ADR-018 D4). */
export function ReadinessBanner() {
  const { t } = useTranslation()
  const { data } = useCalendarReadiness()
  if (!data || data.level === 'OK' || !data.findings?.length) return null

  return (
    <Alert
      type={data.level === 'CRITICAL' ? 'error' : 'warning'}
      showIcon
      style={{ marginBottom: 16 }}
      title={
        <>
          {data.findings.map((f) => (
            <div key={`${f.issue}-${f.bsYear}`}>
              {f.issue && t(`platform.readiness.${f.issue}`, {
                year: f.bsYear, date: formatAd(f.startsOn), days: f.daysUntil,
              })}
            </div>
          ))}
        </>
      }
      description={<>{t('platform.readiness.action')} <Link to="/calendar">{t('platform.readiness.open')}</Link></>}
    />
  )
}