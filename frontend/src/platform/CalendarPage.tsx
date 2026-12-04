import { Alert, App as AntApp, Button, Card, Checkbox, DatePicker, Descriptions, Input, Modal, Space, Table, Typography, type TableColumnsType } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import { PageTitle } from '../components/PageTitle'
import { formatAd, formatBs, formatBsLong } from './bsDate'
import { type DateView, type YearView, convertToAd, convertToBs, useCalendarYears, useConfirmYear } from './calendarApi'
import { useCalendarToday } from './platformApi'
import { CalendarStatusTag } from './StatusTag'

type MonthNo = 1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10 | 11 | 12
const MONTHS: MonthNo[] = [1, 2, 3, 4, 5, 6, 7, 8, 9, 10, 11, 12]

export function CalendarPage() {
  const { t } = useTranslation()
  const today = useCalendarToday()
  const years = useCalendarYears()
  const [confirming, setConfirming] = useState<YearView | null>(null)
  const currentYear = today.data?.bs?.year

  const columns: TableColumnsType<YearView> = [
    { title: t('calendar.fields.year'), dataIndex: 'year', fixed: 'left', width: 80 },
    { title: t('calendar.fields.newYear'), dataIndex: 'startsOn', width: 120, render: (d?: string) => formatAd(d) },
    ...MONTHS.map((m) => ({
      title: t(`platform.monthsShort.m${m}`), key: `m${m}`, width: 48, align: 'center' as const,
      render: (_: unknown, y: YearView) => y.days?.[m - 1],
    })),
    { title: t('calendar.fields.total'), dataIndex: 'totalDays', width: 64, align: 'center' },
    { title: t('calendar.fields.status'), key: 'status', width: 150, render: (_: unknown, y) => <CalendarStatusTag status={y.status} /> },
    {
      title: t('calendar.fields.confirmed'), key: 'confirmed', width: 200,
      render: (_: unknown, y) => (y.status === 'OFFICIAL' && y.updatedAt
        ? `${y.updatedBy}, ${new Date(y.updatedAt).toLocaleDateString()}` : ''),
    },
    {
      title: t('calendar.fields.actions'), key: 'actions', width: 110, fixed: 'right',
      render: (_: unknown, y) => (y.status !== 'OFFICIAL'
        ? <Button size="small" onClick={() => setConfirming(y)}>{t('calendar.confirm')}</Button> : null),
    },
  ]

  return (
    <>
      <PageTitle title={t('calendar.title')} />
      <Typography.Paragraph type="secondary">{t('calendar.intro')}</Typography.Paragraph>

      {today.data && (
        <Card size="small" title={t('calendar.today')} style={{ marginBottom: 16 }}>
          <Descriptions size="small" column={{ xs: 1, md: 3 }} items={[
            { key: 'bs', label: t('calendar.today'), children: `${formatBsLong(today.data.bs, t)} (${formatAd(today.data.ad)})` },
            { key: 'fy', label: t('calendar.fiscalYear'), children: `${today.data.fiscalYear}: ${t('calendar.fiscalYearRange', {
              start: formatBs(today.data.fiscalYearStart), end: formatBs(today.data.fiscalYearEnd) })}` },
            { key: 'status', label: t('calendar.dataStatus'), children: <CalendarStatusTag status={today.data.status} /> },
          ]} />
        </Card>
      )}

      {years.isError && <Alert type="error" showIcon title={t(errorMessageKey(years.error))} style={{ marginBottom: 16 }} />}
      <Table<YearView>
        rowKey="year" size="small" columns={columns} dataSource={years.data} loading={years.isPending}
        pagination={false} scroll={{ x: 1300 }}
        onRow={(y) => (y.year === currentYear ? { style: { fontWeight: 600 } } : {})}
      />

      <Converter />
      <ConfirmYearModal year={confirming} onClose={() => setConfirming(null)} />
    </>
  )
}

function ConfirmYearModal({ year, onClose }: { year: YearView | null; onClose: () => void }) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const confirm = useConfirmYear()
  const [checked, setChecked] = useState(false)
  const close = () => { confirm.reset(); setChecked(false); onClose() }
  if (!year) return null

  const submit = () => {
    if (!checked || confirm.isPending) return
    confirm.mutate({ year: year.year as number, version: year.version ?? undefined }, {
      onSuccess: () => { void message.success(t('calendar.confirmed', { year: year.year })); close() },
    })
  }

  return (
    <Modal open title={t('calendar.confirmTitle', { year: year.year })} okText={t('calendar.confirm')}
           okButtonProps={{ disabled: !checked }} confirmLoading={confirm.isPending}
           onOk={submit} onCancel={close} destroyOnHidden width={640}>
      {confirm.error ? <Alert type="error" showIcon title={t(errorMessageKey(confirm.error))} style={{ marginBottom: 16 }} /> : null}
      <Typography.Paragraph>{t('calendar.confirmIntro')}</Typography.Paragraph>
      <Typography.Paragraph strong>{t('calendar.confirmNewYear', { year: year.year, date: formatAd(year.startsOn) })}</Typography.Paragraph>
      <Typography.Paragraph>{t('calendar.confirmMonths')}</Typography.Paragraph>
      <Descriptions size="small" bordered column={4} style={{ marginBottom: 16 }}
                    items={MONTHS.map((m) => ({ key: m, label: t(`platform.months.m${m}`), children: year.days?.[m - 1] }))} />
      <Alert type="warning" showIcon title={t('calendar.confirmMismatch')} style={{ marginBottom: 16 }} />
      <Checkbox checked={checked} onChange={(e) => setChecked(e.target.checked)}>{t('calendar.confirmCheck')}</Checkbox>
    </Modal>
  )
}

function Converter() {
  const { t } = useTranslation()
  const [result, setResult] = useState<DateView | null>(null)
  const [error, setError] = useState<unknown>(null)
  const [bsText, setBsText] = useState('')

  const run = (convert: () => Promise<DateView>) => {
    setError(null)
    convert().then(setResult, (e) => { setResult(null); setError(e) })
  }

  return (
    <Card size="small" title={t('calendar.converter')} style={{ marginTop: 24 }}>
      <Space wrap>
        <DatePicker placeholder={t('calendar.adDate')}
                    onChange={(d) => d && run(() => convertToBs(d.format('YYYY-MM-DD')))} />
        <Space.Compact>
          <Input placeholder={t('calendar.bsDate')} value={bsText} onChange={(e) => setBsText(e.target.value)}
                 onPressEnter={() => bsText && run(() => convertToAd(bsText.trim()))} style={{ width: 200 }} />
          <Button onClick={() => bsText && run(() => convertToAd(bsText.trim()))}>{t('calendar.toAd')}</Button>
        </Space.Compact>
      </Space>
      {error ? <Alert type="error" showIcon title={t(errorMessageKey(error))} style={{ marginTop: 12 }} /> : null}
      {result && (
        <Typography.Paragraph style={{ marginTop: 12, marginBottom: 0 }}>
          <strong>{formatBsLong(result.bs, t)}</strong> ({formatBs(result.bs)}) = <strong>{formatAd(result.ad)}</strong>
          {' · '}{t('platform.fiscalYear', { label: result.fiscalYear })} <CalendarStatusTag status={result.status} />
        </Typography.Paragraph>
      )}
    </Card>
  )
}