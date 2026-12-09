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
import { OrderStatusTag } from './OrderStatusTag'
import { type OrderStatus, type OrderSummary, PAGE_SIZE, useOrders } from './procurementApi'

const FILTERS: (OrderStatus | 'ALL')[] = ['ALL', 'DRAFT', 'ORDERED', 'PARTIAL', 'RECEIVED', 'CLOSED', 'CANCELLED']

export function PurchaseOrdersPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const { data: me } = useMe()
  const canManage = me ? can(me, Permission.PROCUREMENT_ORDER_MANAGE) : false
  const locations = useInventoryLocations()                  // F87: scoped by inventory.read for now
  const [locationId, setLocationId] = useCurrentLocation(locations.data)
  const [filter, setFilter] = useState<OrderStatus | 'ALL'>('ALL')
  const [page, setPage] = useState(0)
  const orders = useOrders(locationId, filter === 'ALL' ? undefined : filter, page)

  if (locations.isLoading) return <Spin />
  if (!locations.data?.length || locationId == null) return <Empty description={t('inventory.noLocations')} />

  const columns: TableColumnsType<OrderSummary> = [
    { title: t('purchaseOrders.fields.docNo'), key: 'docNo', render: (_: unknown, o) => (
        <Link to={`/purchase-orders/${locationId}/${o.id}`}>{o.docNo ?? t('purchaseOrders.draftNo', { id: o.id })}</Link>) },
    { title: t('purchaseOrders.fields.supplier'), dataIndex: 'supplierName' },
    { title: t('purchaseOrders.fields.status'), key: 'status', render: (_: unknown, o) => <OrderStatusTag status={o.status} /> },
    { title: t('purchaseOrders.fields.orderDate'), dataIndex: 'orderDate', width: 120 },
    { title: t('purchaseOrders.fields.expectedDate'), dataIndex: 'expectedDate', width: 120 },
    { title: t('purchaseOrders.fields.createdBy'), dataIndex: 'createdBy', width: 140 },
  ]

  return (
    <Card title={t('purchaseOrders.title')}
      extra={<Space>
        <LocationPicker locations={locations.data} value={locationId} onChange={(id) => { setLocationId(id); setPage(0) }} />
        {canManage ? <Button type="primary" onClick={() => navigate(`/purchase-orders/${locationId}/new`)}>{t('purchaseOrders.new')}</Button> : null}
      </Space>}>
      <Segmented style={{ marginBottom: 16 }} value={filter} onChange={(v) => { setFilter(v as OrderStatus | 'ALL'); setPage(0) }}
        options={FILTERS.map((f) => ({ value: f, label: f === 'ALL' ? t('purchaseOrders.all') : t(`purchaseOrders.status.${f}`) }))} />
      {orders.error ? <Alert type="error" showIcon style={{ marginBottom: 16 }} message={t(errorMessageKey(orders.error))} /> : null}
      <Table rowKey="id" columns={columns} dataSource={orders.data?.items ?? []} loading={orders.isFetching}
        locale={{ emptyText: t('purchaseOrders.empty') }}
        pagination={{ current: page + 1, pageSize: PAGE_SIZE, total: orders.data?.total ?? 0, showSizeChanger: false,
          onChange: (p) => setPage(p - 1) }} />
    </Card>
  )
}