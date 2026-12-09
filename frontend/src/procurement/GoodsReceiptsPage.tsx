import { Alert, Button, Card, Empty, Segmented, Space, Spin, Table, type TableColumnsType } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { can, Permission } from '../auth/permissions'
import { useMe } from '../auth/useAuth'
import { useCurrentLocation } from '../inventory/currentLocation'
import { useInventoryLocations } from '../inventory/inventoryApi'
import { LocationPicker } from '../inventory/LocationPicker'
import { formatMoney } from './format'
import { type ReceiptStatus, type ReceiptSummary, PAGE_SIZE, useReceipts } from './procurementApi'
import { ReceiptStatusTag } from './ReceiptStatusTag'

const FILTERS: (ReceiptStatus | 'ALL')[] = ['ALL', 'DRAFT', 'POSTED', 'CANCELLED']

export function GoodsReceiptsPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const { data: me } = useMe()
  const canReceive = me ? can(me, Permission.PROCUREMENT_RECEIVE) : false
  const locations = useInventoryLocations()                     // F87
  const [locationId, setLocationId] = useCurrentLocation(locations.data)
  const [filter, setFilter] = useState<ReceiptStatus | 'ALL'>('ALL')
  const [page, setPage] = useState(0)
  const receipts = useReceipts(locationId, filter === 'ALL' ? undefined : filter, page)

  if (locations.isLoading) return <Spin />
  if (!locations.data?.length || locationId == null) return <Empty description={t('inventory.noLocations')} />

  const columns: TableColumnsType<ReceiptSummary> = [
    { title: t('goodsReceipts.fields.docNo'), key: 'docNo', render: (_: unknown, r) => (
        <Link to={`/goods-receipts/${locationId}/${r.id}`}>{r.docNo ?? t('goodsReceipts.draftNo', { id: r.id })}</Link>) },
    { title: t('goodsReceipts.fields.supplier'), dataIndex: 'supplierName' },
    { title: t('goodsReceipts.fields.invoiceNo'), dataIndex: 'supplierInvoiceNo' },
    { title: t('goodsReceipts.fields.status'), key: 'status', render: (_: unknown, r) => <ReceiptStatusTag status={r.status} /> },
    { title: t('goodsReceipts.fields.receivedDate'), dataIndex: 'receivedDate', width: 120 },
    { title: t('goodsReceipts.fields.total'), key: 'total', align: 'right', render: (_: unknown, r) => formatMoney(r.totalAmount) },
  ]

  return (
    <Card title={t('goodsReceipts.title')}
      extra={<Space>
        <LocationPicker locations={locations.data} value={locationId} onChange={(id) => { setLocationId(id); setPage(0) }} />
        {canReceive ? <Button type="primary" onClick={() => navigate(`/goods-receipts/${locationId}/new`)}>{t('goodsReceipts.new')}</Button> : null}
      </Space>}>
      <Segmented style={{ marginBottom: 16 }} value={filter} onChange={(v) => { setFilter(v as ReceiptStatus | 'ALL'); setPage(0) }}
        options={FILTERS.map((f) => ({ value: f, label: f === 'ALL' ? t('goodsReceipts.all') : t(`goodsReceipts.status.${f}`) }))} />
      {receipts.error ? <Alert type="error" showIcon style={{ marginBottom: 16 }} message={t(errorMessageKey(receipts.error))} /> : null}
      <Table rowKey="id" columns={columns} dataSource={receipts.data?.items ?? []} loading={receipts.isFetching}
        locale={{ emptyText: t('goodsReceipts.empty') }}
        pagination={{ current: page + 1, pageSize: PAGE_SIZE, total: receipts.data?.total ?? 0, showSizeChanger: false,
          onChange: (p) => setPage(p - 1) }} />
    </Card>
  )
}