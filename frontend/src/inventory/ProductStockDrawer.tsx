import { Alert, Drawer, Table, Tag, Typography, type TableColumnsType } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import { ExpiryTag } from './ExpiryTag'
import { formatDateTime, formatQty } from './format'
import { type BatchRow, type CardRow, PAGE_SIZE, useBatches, useStockCard } from './inventoryApi'

export interface OpenedProduct { id: number; name: string }

/** Batches of one product at a location (FEFO order) and its stock card. */
export function ProductStockDrawer({ locationId, product, onClose }: {
  locationId: number
  product?: OpenedProduct
  onClose: () => void
}) {
  return (
    <Drawer open={product != null} onClose={onClose} title={product?.name} size="large" destroyOnHidden>
      {product ? <DrawerBody key={product.id} locationId={locationId} productId={product.id} /> : null}
    </Drawer>
  )
}

function DrawerBody({ locationId, productId }: { locationId: number; productId: number }) {
  const { t } = useTranslation()
  const [page, setPage] = useState(0)
  const batches = useBatches(locationId, productId)
  const card = useStockCard(locationId, productId, page)
  const error = batches.error ?? card.error

  const batchColumns: TableColumnsType<BatchRow> = [
    { title: t('inventory.fields.batchNo'), key: 'batchNo', render: (_: unknown, b) => (
        <>{b.batchNo}{b.autoNumber ? <Tag style={{ marginLeft: 6 }}>{t('inventory.auto')}</Tag> : null}</>) },
    { title: t('inventory.fields.expiryDate'), key: 'expiry', render: (_: unknown, b) => <ExpiryTag date={b.expiryDate} state={b.expiryState} /> },
    { title: t('inventory.fields.status'), dataIndex: 'status', width: 110 },
    { title: t('inventory.fields.onHand'), key: 'onHand', align: 'right', render: (_: unknown, b) => formatQty(b.onHand) },
    { title: t('inventory.fields.available'), key: 'available', align: 'right', render: (_: unknown, b) => formatQty(b.available) },
  ]

  const cardColumns: TableColumnsType<CardRow> = [
    { title: t('inventory.fields.at'), key: 'at', width: 150, render: (_: unknown, r) => formatDateTime(r.at) },
    { title: t('inventory.fields.type'), key: 'type', render: (_: unknown, r) => (r.type ? t(`inventory.movement.${r.type}`) : '') },
    { title: t('inventory.fields.batchNo'), dataIndex: 'batchNo' },
    { title: t('inventory.fields.in'), key: 'in', align: 'right', render: (_: unknown, r) => (r.qtyIn ? formatQty(r.qtyIn) : '') },
    { title: t('inventory.fields.out'), key: 'out', align: 'right', render: (_: unknown, r) => (r.qtyOut ? formatQty(r.qtyOut) : '') },
    { title: t('inventory.fields.balance'), key: 'balance', align: 'right', render: (_: unknown, r) => formatQty(r.batchBalanceAfter) },
    { title: t('inventory.fields.by'), dataIndex: 'by' },
    { title: t('inventory.fields.reason'), key: 'reason', render: (_: unknown, r) => (
        <>{r.reason}{r.docType ? <Typography.Text type="secondary"> · {r.docType}{r.docId ? ` #${r.docId}` : ''}</Typography.Text> : null}</>) },
  ]

  return (
    <>
      {error ? <Alert type="error" showIcon style={{ marginBottom: 16 }} message={t(errorMessageKey(error))} /> : null}
      <Typography.Title level={5}>{t('inventory.batchesHere')}</Typography.Title>
      <Table rowKey="batchId" size="small" columns={batchColumns} dataSource={batches.data ?? []}
        loading={batches.isFetching} pagination={false} />
      <Typography.Title level={5} style={{ marginTop: 24 }}>{t('inventory.card')}</Typography.Title>
      <Table rowKey="id" size="small" columns={cardColumns} dataSource={card.data?.items ?? []} loading={card.isFetching}
        pagination={{ current: page + 1, pageSize: PAGE_SIZE, total: card.data?.total ?? 0, showSizeChanger: false,
          onChange: (p) => setPage(p - 1) }} />
    </>
  )
}