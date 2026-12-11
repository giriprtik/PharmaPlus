import { Alert, Button, Card, Descriptions, Popconfirm, Space, Spin, Table, Typography, type TableColumnsType } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { can, Permission } from '../auth/permissions'
import { useMe } from '../auth/useAuth'
import { formatQty } from '../inventory/format'
import { formatMoney } from './format'
import { ProcurementProblem } from './ProcurementProblem'
import { type ReceiptLineView, useReceipt, useReceiptAction } from './procurementApi'
import { ReceiptStatusTag } from './ReceiptStatusTag'

const cost = (n?: number | null) => (n == null ? '' : Number(n).toLocaleString('en-IN', { minimumFractionDigits: 4, maximumFractionDigits: 4 }))

export function GoodsReceiptPage() {
  const { t } = useTranslation()
  const params = useParams()
  const locationId = Number(params.locationId)
  const receiptId = Number(params.receiptId)
  const { data: me } = useMe()
  const receipt = useReceipt(locationId, receiptId)
  const act = useReceiptAction(locationId)
  const [problem, setProblem] = useState<unknown>()

  if (receipt.isLoading) return <Spin />
  if (receipt.error || !receipt.data) return <Alert type="error" showIcon message={t(errorMessageKey(receipt.error))} />

  const r = receipt.data
  const canReceive = me ? can(me, Permission.PROCUREMENT_RECEIVE) : false
  const run = (action: 'post' | 'cancel') => {
    setProblem(undefined)
    act.mutate({ id: r.id ?? receiptId, version: r.version ?? 0, action }, { onError: setProblem })
  }

  const columns: TableColumnsType<ReceiptLineView> = [
    { title: '#', dataIndex: 'lineNo', width: 40 },
    { title: t('purchaseOrders.fields.product'), key: 'product', render: (_: unknown, l) => `${l.productCode ?? ''} ${l.productName ?? ''}` },
    { title: t('purchaseOrders.fields.pack'), key: 'pack', render: (_: unknown, l) => `${l.packName} × ${formatQty(l.packSize)}` },
    { title: t('goodsReceipts.fields.batchNo'), dataIndex: 'batchNo' },
    { title: t('goodsReceipts.fields.expiryDate'), dataIndex: 'expiryDate' },
    { title: t('goodsReceipts.fields.mrp'), key: 'mrp', align: 'right', render: (_: unknown, l) => formatMoney(l.mrp) },
    { title: t('purchaseOrders.fields.qty'), key: 'qty', align: 'right', render: (_: unknown, l) => formatQty(l.qty) },
    { title: t('purchaseOrders.fields.freeQty'), key: 'free', align: 'right', render: (_: unknown, l) => (l.freeQty ? formatQty(l.freeQty) : '') },
    { title: t('purchaseOrders.fields.rate'), key: 'rate', align: 'right', render: (_: unknown, l) => formatMoney(l.rate) },
    { title: t('purchaseOrders.fields.net'), key: 'net', align: 'right', render: (_: unknown, l) => formatMoney(l.amounts?.net) },
    { title: t('purchaseOrders.fields.vat'), key: 'vat', align: 'right', render: (_: unknown, l) => formatMoney(l.amounts?.vat) },
    { title: t('purchaseOrders.fields.total'), key: 'total', align: 'right', render: (_: unknown, l) => formatMoney(l.amounts?.total) },
    { title: t('goodsReceipts.fields.unitCost'), key: 'cost', align: 'right', render: (_: unknown, l) => cost(l.unitCost) },
  ]

  return (
    <Card title={`${t('goodsReceipts.title')}: ${r.docNo ?? t('goodsReceipts.draftNo', { id: r.id })}`}
      extra={<Link to="/goods-receipts">{t('goodsReceipts.back')}</Link>}>
      <ProcurementProblem error={problem} />
      <Descriptions size="small" column={2} style={{ marginBottom: 16 }} items={[
        { key: 'status', label: t('goodsReceipts.fields.status'), children: <ReceiptStatusTag status={r.status} /> },
        { key: 'supplier', label: t('goodsReceipts.fields.supplier'), children: `${r.supplierName ?? ''} (${r.supplierPan ?? ''})` },
        { key: 'invoice', label: t('goodsReceipts.fields.invoiceNo'), children: `${r.supplierInvoiceNo ?? ''} · ${r.supplierInvoiceDate ?? ''}` },
        ...(r.purchaseOrderId ? [{ key: 'po', label: t('goodsReceipts.fields.order'),
          children: <Link to={`/purchase-orders/${locationId}/${r.purchaseOrderId}`}>{r.purchaseOrderNo ?? `#${r.purchaseOrderId}`}</Link> }] : []),
        ...(r.receivedDate ? [{ key: 'received', label: t('goodsReceipts.fields.receivedDate'), children: `${r.receivedDate} · ${r.postedBy ?? ''}` }] : []),
        { key: 'vat', label: t('goodsReceipts.fields.vatRate'), children: `${r.vatRatePercent ?? ''}%` },
        ...(r.note ? [{ key: 'note', label: t('goodsReceipts.fields.note'), children: r.note }] : []),
      ]} />
      <Table rowKey="id" size="small" scroll={{ x: true }} columns={columns} dataSource={r.lines ?? []} pagination={false} />
      <Typography.Paragraph strong style={{ marginTop: 16, textAlign: 'right' }}>
        {t('purchaseOrders.fields.net')} {formatMoney(r.totals?.net)} · {t('purchaseOrders.fields.vat')} {formatMoney(r.totals?.vat)} ·{' '}
        {t('purchaseOrders.fields.total')} {formatMoney(r.totals?.total)}
      </Typography.Paragraph>

      {canReceive && r.status === 'DRAFT' && (
        <Space wrap>
          <Link to={`/goods-receipts/${locationId}/${r.id}/edit`}><Button>{t('goodsReceipts.actions.edit')}</Button></Link>
          <Popconfirm title={t('goodsReceipts.confirm.post')} onConfirm={() => run('post')}>
            <Button type="primary" loading={act.isPending}>{t('goodsReceipts.actions.post')}</Button>
          </Popconfirm>
          <Popconfirm title={t('goodsReceipts.confirm.cancel')} onConfirm={() => run('cancel')}>
            <Button danger loading={act.isPending}>{t('goodsReceipts.actions.cancel')}</Button>
          </Popconfirm>
        </Space>
      )}
      {r.status === 'POSTED' && can(me, Permission.PROCUREMENT_RETURN) && (
        <Link to={`/supplier-returns/${locationId}/new?receiptId=${r.id}`}>
          <Button>{t('supplierReturns.start')}</Button>
          </Link>
      )}
    </Card>
  )
}