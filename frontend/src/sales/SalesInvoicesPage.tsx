import { Card, Input, Select, Space, Table, Tag, Typography } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router'
import { useInventoryLocations } from '../inventory/inventoryApi'
import { money, nepalTime, nepalToday, PAGE_SIZE, useDayList, type InvoiceSummary } from './salesApi'

/** The day list: one selling location, one day, newest first. */
export function SalesInvoicesPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const locations = useInventoryLocations()
  const sellAt = (locations.data ?? []).filter((l) => l.allowsSale)
  const [chosen, setChosen] = useState<number>()
  const locationId = chosen ?? sellAt[0]?.id
  const [date, setDate] = useState(nepalToday)
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  const day = useDayList(locationId, date, q, page)

  return (
    <div>
      <Typography.Title level={3}>{t('sales.list.title')}</Typography.Title>
      <Space style={{ marginBottom: 16 }} wrap>
        <Select<number> aria-label={t('sales.pos.location')} style={{ width: 260 }} value={locationId} loading={locations.isLoading}
          onChange={(id) => { setChosen(id); setPage(0) }}
          options={sellAt.map((l) => ({ value: l.id ?? 0, label: `${l.name} · ${l.branchName}` }))} />
        <Input type="date" aria-label={t('sales.list.date')} value={date} max={nepalToday()} style={{ width: 160 }}
          onChange={(e) => { if (e.target.value) { setDate(e.target.value); setPage(0) } }} />
        <Input.Search aria-label={t('sales.list.search')} placeholder={t('sales.list.search')} allowClear style={{ width: 280 }}
          onSearch={(v) => { setQ(v.trim()); setPage(0) }} />
      </Space>
      <Card size="small" style={{ marginBottom: 16 }}>
        <Space size="large">
          <span>{t('sales.list.count', { count: day.data?.total ?? 0 })}</span>
          <strong>{t('sales.list.dayTotal')}: {money(day.data?.dayTotal)}</strong>
        </Space>
      </Card>
      <Table<InvoiceSummary> rowKey="id" size="small" loading={day.isFetching} dataSource={day.data?.items ?? []}
        onRow={(r) => ({ onClick: () => navigate(`/sales/invoices/${locationId}/${r.id}`), style: { cursor: 'pointer' } })}
        pagination={{ current: page + 1, pageSize: PAGE_SIZE, total: day.data?.total ?? 0, showSizeChanger: false,
          onChange: (p) => setPage(p - 1) }}
        columns={[
          { title: t('sales.list.columns.docNo'), dataIndex: 'docNo' },
          { title: t('sales.list.columns.time'), dataIndex: 'issuedAt', render: (v?: string) => nepalTime(v) },
          { title: t('sales.list.columns.cashier'), dataIndex: 'cashier' },
          { title: t('sales.list.columns.customer'), dataIndex: 'customerName' },
          { title: t('sales.list.columns.payment'), dataIndex: 'paymentMethods',
            render: (m?: string[]) => (m ?? []).map((x) => <Tag key={x}>{t(`sales.payment.methods.${x as 'CASH' | 'CARD' | 'QR'}`)}</Tag>) },
          { title: t('sales.list.columns.total'), dataIndex: 'total', align: 'right', render: (v?: number) => money(v) },
        ]} />
    </div>
  )
}