import { Alert, Button, Card, Descriptions, Popconfirm, Space, Spin, Table, Typography, type TableColumnsType } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams, useNavigate } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { can, Permission } from '../auth/permissions'
import { useMe } from '../auth/useAuth'
import { formatQty } from '../inventory/format'
import { formatMoney } from './format'
import { OrderStatusTag } from './OrderStatusTag'
import { ProcurementProblem } from './ProcurementProblem'
import { type OrderAction, type OrderLineView, useOrder, useOrderAction } from './procurementApi'

export function PurchaseOrderPage() {
  const { t } = useTranslation()
  const params = useParams()
  const locationId = Number(params.locationId)
  const orderId = Number(params.orderId)
  const { data: me } = useMe()
  const order = useOrder(locationId, orderId)
  const act = useOrderAction(locationId)
  const [problem, setProblem] = useState<unknown>()
  const navigate = useNavigate()

  if (order.isLoading) return <Spin />
  if (order.error || !order.data) return <Alert type="error" showIcon message={t(errorMessageKey(order.error))} />

  const o = order.data
  const canManage = me ? can(me, Permission.PROCUREMENT_ORDER_MANAGE) : false
  const run = (action: OrderAction) => {
    setProblem(undefined)
    act.mutate({ id: o.id ?? orderId, version: o.version ?? 0, action }, { onError: setProblem })
  }
  const confirm = (action: OrderAction, label: string, danger = false) => (
    <Popconfirm title={t(`purchaseOrders.confirm.${action}`)} onConfirm={() => run(action)}>
      <Button type={action === 'order' ? 'primary' : 'default'} danger={danger} loading={act.isPending}>{label}</Button>
    </Popconfirm>
  )

  const columns: TableColumnsType<OrderLineView> = [
    { title: t('purchaseOrders.fields.line'), dataIndex: 'lineNo', width: 50 },
    { title: t('purchaseOrders.fields.product'), key: 'product', render: (_: unknown, l) => `${l.productCode ?? ''} ${l.productName ?? ''}` },
    { title: t('purchaseOrders.fields.pack'), key: 'pack', render: (_: unknown, l) => `${l.packName} × ${formatQty(l.packSize)}` },
    { title: t('purchaseOrders.fields.qty'), key: 'qty', align: 'right', render: (_: unknown, l) => formatQty(l.qty) },
    { title: t('purchaseOrders.fields.freeQty'), key: 'free', align: 'right', render: (_: unknown, l) => (l.freeQty ? formatQty(l.freeQty) : '') },
    { title: t('purchaseOrders.fields.rate'), key: 'rate', align: 'right', render: (_: unknown, l) => formatMoney(l.rate) },
    { title: t('purchaseOrders.fields.discount'), key: 'disc', align: 'right', render: (_: unknown, l) => (l.discountPercent ? formatQty(l.discountPercent) : '') },
    { title: t('purchaseOrders.fields.received'), key: 'received', align: 'right', render: (_: unknown, l) => formatQty(l.receivedQty) },
    { title: t('purchaseOrders.fields.net'), key: 'net', align: 'right', render: (_: unknown, l) => formatMoney(l.amounts?.net) },
    { title: t('purchaseOrders.fields.vat'), key: 'vat', align: 'right', render: (_: unknown, l) => formatMoney(l.amounts?.vat) },
    { title: t('purchaseOrders.fields.total'), key: 'total', align: 'right', render: (_: unknown, l) => formatMoney(l.amounts?.total) },
  ]

  return (
    <Card title={`${t('purchaseOrders.title')}: ${o.docNo ?? t('purchaseOrders.draftNo', { id: o.id })}`}
      extra={<Link to="/purchase-orders">{t('purchaseOrders.back')}</Link>}>
      <ProcurementProblem error={problem} />
      <Descriptions size="small" column={2} style={{ marginBottom: 16 }} items={[
        { key: 'status', label: t('purchaseOrders.fields.status'), children: <OrderStatusTag status={o.status} /> },
        { key: 'supplier', label: t('purchaseOrders.fields.supplier'), children: `${o.supplierName ?? ''} (${o.supplierPan ?? ''})` },
        { key: 'orderDate', label: t('purchaseOrders.fields.orderDate'), children: o.orderDate ?? '' },
        { key: 'expected', label: t('purchaseOrders.fields.expectedDate'), children: o.expectedDate ?? '' },
        { key: 'created', label: t('purchaseOrders.fields.createdBy'), children: o.createdBy ?? '' },
        ...(o.note ? [{ key: 'note', label: t('purchaseOrders.fields.note'), children: o.note }] : []),
      ]} />
      <Table rowKey="id" size="small" columns={columns} dataSource={o.lines ?? []} pagination={false} />

      <Descriptions size="small" column={4} style={{ marginTop: 16 }}
        title={<Typography.Text strong>{t('purchaseOrders.totals', { rate: o.vatRatePercent })}</Typography.Text>} items={[
          { key: 'gross', label: 'Gross', children: formatMoney(o.totals?.gross) },
          { key: 'net', label: t('purchaseOrders.fields.net'), children: formatMoney(o.totals?.net) },
          { key: 'vat', label: t('purchaseOrders.fields.vat'), children: formatMoney(o.totals?.vat) },
          { key: 'total', label: t('purchaseOrders.fields.total'), children: <Typography.Text strong>{formatMoney(o.totals?.total)}</Typography.Text> },
        ]} />

      {canManage ? (
        <Space style={{ marginTop: 16 }} wrap>
          {o.status === 'DRAFT' ? <Link to={`/purchase-orders/${locationId}/${o.id}/edit`}><Button>{t('purchaseOrders.actions.edit')}</Button></Link> : null}
          {o.status === 'DRAFT' ? confirm('order', t('purchaseOrders.actions.order')) : null}
          {o.status === 'DRAFT' || o.status === 'ORDERED' ? confirm('cancel', t('purchaseOrders.actions.cancel'), true) : null}
          {o.status === 'PARTIAL' ? confirm('close', t('purchaseOrders.actions.close')) : null}
          {(o.status === 'ORDERED' || o.status === 'PARTIAL') && me && can(me, Permission.PROCUREMENT_RECEIVE) ? (
            <Button type="primary" onClick={() => navigate(`/goods-receipts/${locationId}/new?po=${o.id}`)}>
              {t('purchaseOrders.actions.receive')}</Button>
          ) : null}
        </Space>
      ) : null}
    </Card>
  )
}