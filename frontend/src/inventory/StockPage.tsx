import { Alert, Button, Card, Empty, Input, Spin, Table, Tabs, Typography, type TableColumnsType } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import { useCurrentLocation } from './currentLocation'
import { ExpiryTag } from './ExpiryTag'
import { formatQty } from './format'
import { type ExpiringRow, type StockRow, PAGE_SIZE, useInventoryLocations, useNearExpiry, useStock } from './inventoryApi'
import { LocationPicker } from './LocationPicker'
import { type OpenedProduct, ProductStockDrawer } from './ProductStockDrawer'

export function StockPage() {
  const { t } = useTranslation()
  const locations = useInventoryLocations()
  const [locationId, setLocationId] = useCurrentLocation(locations.data)
  const [opened, setOpened] = useState<OpenedProduct>()

  if (locations.isLoading) return <Spin />
  if (locations.error) return <Alert type="error" showIcon message={t(errorMessageKey(locations.error))} />
  if (!locations.data?.length || locationId == null) return <Empty description={t('inventory.noLocations')} />

  return (
    <Card title={t('inventory.title')}
      extra={<LocationPicker locations={locations.data} value={locationId} onChange={setLocationId} />}>
      <Tabs items={[
        { key: 'stock', label: t('inventory.tabs.stock'),
          children: <StockTab key={locationId} locationId={locationId} onOpen={setOpened} /> },
        { key: 'expiry', label: t('inventory.tabs.nearExpiry'),
          children: <NearExpiryTab key={locationId} locationId={locationId} onOpen={setOpened} /> },
      ]} />
      <ProductStockDrawer locationId={locationId} product={opened} onClose={() => setOpened(undefined)} />
    </Card>
  )
}

function StockTab({ locationId, onOpen }: { locationId: number; onOpen: (p: OpenedProduct) => void }) {
  const { t } = useTranslation()
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  const stock = useStock(locationId, q, page)

  const columns: TableColumnsType<StockRow> = [
    { title: t('inventory.fields.product'), key: 'product', render: (_: unknown, r) => (
        <Button type="link" style={{ padding: 0 }} onClick={() => onOpen({ id: r.productId ?? 0, name: r.productName ?? '' })}>
          {r.productName}
          {r.localName ? <Typography.Text type="secondary"> · {r.localName}</Typography.Text> : null}
        </Button>) },
    { title: t('inventory.fields.unit'), dataIndex: 'baseUnitCode', width: 100 },
    { title: t('inventory.fields.onHand'), key: 'onHand', align: 'right', render: (_: unknown, r) => formatQty(r.onHand) },
    { title: t('inventory.fields.available'), key: 'available', align: 'right', render: (_: unknown, r) => formatQty(r.available) },
    { title: t('inventory.fields.batches'), dataIndex: 'batchCount', align: 'right', width: 90 },
    { title: t('inventory.fields.nearestExpiry'), key: 'expiry', render: (_: unknown, r) => <ExpiryTag date={r.nearestExpiry} state={r.expiryState} /> },
  ]

  return (
    <>
      {stock.error ? <Alert type="error" showIcon style={{ marginBottom: 16 }} message={t(errorMessageKey(stock.error))} /> : null}
      <Input.Search allowClear placeholder={t('inventory.search')} style={{ maxWidth: 360, marginBottom: 16 }}
        onSearch={(value) => { setQ(value.trim()); setPage(0) }} />
      <Table rowKey="productId" columns={columns} dataSource={stock.data?.items ?? []} loading={stock.isFetching}
        locale={{ emptyText: t('inventory.nothing') }}
        pagination={{ current: page + 1, pageSize: PAGE_SIZE, total: stock.data?.total ?? 0, showSizeChanger: false,
          onChange: (p) => setPage(p - 1) }} />
    </>
  )
}

function NearExpiryTab({ locationId, onOpen }: { locationId: number; onOpen: (p: OpenedProduct) => void }) {
  const { t } = useTranslation()
  const [page, setPage] = useState(0)
  const expiring = useNearExpiry(locationId, page)

  const columns: TableColumnsType<ExpiringRow> = [
    { title: t('inventory.fields.product'), key: 'product', render: (_: unknown, r) => (
        <Button type="link" style={{ padding: 0 }} onClick={() => onOpen({ id: r.productId ?? 0, name: r.productName ?? '' })}>
          {r.productName}
        </Button>) },
    { title: t('inventory.fields.batchNo'), dataIndex: 'batchNo' },
    { title: t('inventory.fields.expiryDate'), key: 'expiry', render: (_: unknown, r) => <ExpiryTag date={r.expiryDate} state={r.expiryState} /> },
    { title: t('inventory.fields.onHand'), key: 'onHand', align: 'right',
      render: (_: unknown, r) => `${formatQty(r.onHand)} ${r.baseUnitCode ?? ''}` },
  ]

  return (
    <>
      {expiring.error ? <Alert type="error" showIcon style={{ marginBottom: 16 }} message={t(errorMessageKey(expiring.error))} /> : null}
      <Table rowKey="batchId" columns={columns} dataSource={expiring.data?.items ?? []} loading={expiring.isFetching}
        locale={{ emptyText: t('inventory.nothingExpiring') }}
        pagination={{ current: page + 1, pageSize: PAGE_SIZE, total: expiring.data?.total ?? 0, showSizeChanger: false,
          onChange: (p) => setPage(p - 1) }} />
    </>
  )
}