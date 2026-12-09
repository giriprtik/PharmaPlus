import { Alert, Button, Card, Input, InputNumber, Select, Space, Spin, Typography } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useParams } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { useProduct, useProducts } from '../catalog/catalogApi'
import { formatMoney, lineNet } from './format'
import { ProcurementProblem } from './ProcurementProblem'
import { type OrderLineView, type OrderView, useCreateOrder, useOrder, useSuppliers, useUpdateOrder } from './procurementApi'

interface DraftLine {
  key: string
  productId?: number
  productLabel?: string
  packUnitId?: number
  qty?: number
  freeQty?: number
  rate?: number
  discountPercent?: number
}

let seq = 0
const newKey = () => `po-line-${++seq}`
const fromView = (l: OrderLineView): DraftLine => ({
  key: newKey(), productId: l.productId, productLabel: [l.productCode, l.productName].filter(Boolean).join(' '),
  packUnitId: l.packUnitId, qty: l.qty, freeQty: l.freeQty || undefined, rate: l.rate,
  discountPercent: l.discountPercent || undefined,
})

export function PurchaseOrderEditPage() {
  const { t } = useTranslation()
  const params = useParams()
  const locationId = Number(params.locationId)
  const orderId = params.orderId ? Number(params.orderId) : undefined
  const existing = useOrder(locationId, orderId ?? 0)

  if (orderId != null) {
    if (existing.isLoading) return <Spin />
    if (existing.error || !existing.data) return <Alert type="error" showIcon message={t(errorMessageKey(existing.error))} />
    return <Editor key={orderId} locationId={locationId} order={existing.data} />
  }
  return <Editor locationId={locationId} />
}

function Editor({ locationId, order }: { locationId: number; order?: OrderView }) {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const create = useCreateOrder(locationId)
  const update = useUpdateOrder(locationId)
  const [supplierId, setSupplierId] = useState<number | undefined>(order?.supplierId)
  const [expectedDate, setExpectedDate] = useState(order?.expectedDate ?? '')
  const [note, setNote] = useState(order?.note ?? '')
  const [lines, setLines] = useState<DraftLine[]>(() => (order?.lines?.length ? order.lines.map(fromView) : [{ key: newKey() }]))
  const [problem, setProblem] = useState<unknown>()

  const change = (key: string, patch: Partial<DraftLine>) =>
    setLines((all) => all.map((l) => (l.key === key ? { ...l, ...patch } : l)))

  const save = () => {
    setProblem(undefined)
    const body = {
      supplierId, expectedDate: expectedDate || undefined, note: note.trim() || undefined,
      lines: lines.map((l) => ({ productId: l.productId, packUnitId: l.packUnitId, qty: l.qty, freeQty: l.freeQty,
        rate: l.rate, discountPercent: l.discountPercent })),
    }
    const done = (saved: OrderView) => navigate(`/purchase-orders/${locationId}/${saved.id}`)
    if (order) update.mutate({ id: order.id ?? 0, body: { ...body, version: order.version ?? 0 } }, { onSuccess: done, onError: setProblem })
    else create.mutate(body, { onSuccess: done, onError: setProblem })
  }

  return (
    <Card title={order ? t('purchaseOrders.editTitle') : t('purchaseOrders.new')}
      extra={<Link to="/purchase-orders">{t('purchaseOrders.back')}</Link>}>
      <ProcurementProblem error={problem} />
      <Space wrap style={{ marginBottom: 16 }}>
        <SupplierSelect value={supplierId} label={order?.supplierName} onChange={setSupplierId} />
        <Input type="date" aria-label={t('purchaseOrders.fields.expectedDate')} style={{ width: 170 }}
          value={expectedDate} onChange={(e) => setExpectedDate(e.target.value)} />
      </Space>

      <Typography.Title level={5}>{t('purchaseOrders.lines')}</Typography.Title>
      {lines.map((line, i) => (
        <LineRow key={line.key} index={i} line={line} onChange={(p) => change(line.key, p)}
          onRemove={lines.length > 1 ? () => setLines((all) => all.filter((l) => l.key !== line.key)) : undefined} />
      ))}
      <Button style={{ marginBottom: 16 }} onClick={() => setLines((all) => [...all, { key: newKey() }])}>{t('purchaseOrders.addLine')}</Button>
      <Typography.Paragraph type="secondary">{t('purchaseOrders.vatNote')}</Typography.Paragraph>

      <Input.TextArea aria-label={t('purchaseOrders.fields.note')} placeholder={t('purchaseOrders.fields.note')}
        maxLength={500} rows={2} value={note} onChange={(e) => setNote(e.target.value)} style={{ marginBottom: 16 }} />
      <Button type="primary" loading={create.isPending || update.isPending} onClick={save}>{t('purchaseOrders.save')}</Button>
    </Card>
  )
}

function LineRow({ index, line, onChange, onRemove }: {
  index: number; line: DraftLine; onChange: (p: Partial<DraftLine>) => void; onRemove?: () => void
}) {
  const { t } = useTranslation()
  const net = lineNet(line.qty, line.rate, line.discountPercent)
  return (
    <Space wrap align="start" style={{ display: 'flex', marginBottom: 12 }}>
      <Typography.Text strong style={{ display: 'inline-block', width: 24, paddingTop: 5 }}>{index + 1}</Typography.Text>
      <ProductSearch value={line.productId} label={line.productLabel}
        onChange={(productId, productLabel) => onChange({ productId, productLabel, packUnitId: undefined })} />
      <PackSelect productId={line.productId} value={line.packUnitId} onChange={(packUnitId) => onChange({ packUnitId })} />
      <InputNumber<number> aria-label={t('purchaseOrders.fields.qty')} placeholder={t('purchaseOrders.fields.qty')} min={0}
        style={{ width: 100 }} value={line.qty} onChange={(v) => onChange({ qty: v ?? undefined })} />
      <InputNumber<number> aria-label={t('purchaseOrders.fields.freeQty')} placeholder={t('purchaseOrders.fields.freeQty')} min={0}
        style={{ width: 90 }} value={line.freeQty} onChange={(v) => onChange({ freeQty: v ?? undefined })} />
      <InputNumber<number> aria-label={t('purchaseOrders.fields.rate')} placeholder={t('purchaseOrders.fields.rate')} min={0}
        style={{ width: 120 }} value={line.rate} onChange={(v) => onChange({ rate: v ?? undefined })} />
      <InputNumber<number> aria-label={t('purchaseOrders.fields.discount')} placeholder={t('purchaseOrders.fields.discount')}
        min={0} max={100} style={{ width: 90 }} value={line.discountPercent} onChange={(v) => onChange({ discountPercent: v ?? undefined })} />
      <Typography.Text style={{ display: 'inline-block', minWidth: 110, paddingTop: 5, textAlign: 'right' }}>
        {net == null ? '' : `${t('purchaseOrders.fields.net')}: ${formatMoney(net)}`}
      </Typography.Text>
      {onRemove ? <Button onClick={onRemove}>{t('purchaseOrders.removeLine')}</Button> : null}
    </Space>
  )
}

function SupplierSelect({ value, label, onChange }: { value?: number; label?: string; onChange: (id: number) => void }) {
  const { t } = useTranslation()
  const [q, setQ] = useState('')
  const suppliers = useSuppliers(q, true, 0)
  const options = (suppliers.data?.items ?? []).map((s) => ({ value: s.id ?? 0, label: `${s.name} (${s.panVatNo})` }))
  if (value != null && label && !options.some((o) => o.value === value)) options.unshift({ value, label })
  return (
    <Select<number> aria-label={t('purchaseOrders.fields.supplier')} placeholder={t('purchaseOrders.searchSupplier')}
      showSearch filterOption={false} onSearch={setQ} style={{ width: 320 }} value={value} options={options} onChange={onChange} />
  )
}

function ProductSearch({ value, label, onChange }: { value?: number; label?: string; onChange: (id: number, label: string) => void }) {
  const { t } = useTranslation()
  const [q, setQ] = useState('')
  const products = useProducts({ q, active: true }, 0)
  const options = (products.data?.items ?? []).map((p) => ({ value: p.id ?? 0, label: `${p.code ?? ''} ${p.name ?? ''}` }))
  if (value != null && label && !options.some((o) => o.value === value)) options.unshift({ value, label })
  return (
    <Select<number> aria-label={t('purchaseOrders.fields.product')} placeholder={t('purchaseOrders.searchProduct')}
      showSearch filterOption={false} onSearch={setQ} style={{ width: 260 }} value={value} options={options}
      onChange={(id) => onChange(id, options.find((o) => o.value === id)?.label ?? '')} />
  )
}

/** Only purchasable, active packs; picked automatically when there is exactly one. */
function PackSelect({ productId, value, onChange }: { productId?: number; value?: number; onChange: (id: number) => void }) {
  const { t } = useTranslation()
  const product = useProduct(productId)
  const packs = (product.data?.packs ?? []).filter((p) => p.purchasable && p.active)           // pack field
  const preferred = packs.find((p) => p.defaultPurchase) ?? (packs.length === 1 ? packs[0] : undefined)
  if (value == null && preferred?.id != null) queueMicrotask(() => onChange(preferred.id as number))
  return (
    <Select<number> aria-label={t('purchaseOrders.choosePack')} placeholder={t('purchaseOrders.choosePack')}
      style={{ width: 150 }} disabled={productId == null} value={value} onChange={onChange} loading={product.isFetching}
      options={packs.map((p) => ({ value: p.id ?? 0, label: `${p.name} × ${p.baseQty}` }))} />                  // pack field
  )
}