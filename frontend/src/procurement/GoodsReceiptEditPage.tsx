import { Alert, Button, Card, Input, InputNumber, Select, Space, Spin, Typography } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { formatMoney, lineNet } from './format'
import { PackSelect, ProductSearch, SupplierSelect } from './pickers'
import { ProcurementProblem } from './ProcurementProblem'
import { type OrderView, type ReceiptLineView, type ReceiptView, useCreateReceipt, useOpenOrders, useOrder,
  useReceipt, useUpdateReceipt } from './procurementApi'

interface DraftLine {
  key: string
  purchaseOrderLineId?: number
  productId?: number
  productLabel?: string
  packUnitId?: number
  batchNo?: string
  mfgDate?: string
  expiryDate?: string
  mrp?: number
  qty?: number
  freeQty?: number
  rate?: number
  discountPercent?: number
}

let seq = 0
const newKey = () => `grn-line-${++seq}`
const todayInNepal = () => new Date().toLocaleDateString('en-CA', { timeZone: 'Asia/Kathmandu' })   // YYYY-MM-DD

const fromView = (l: ReceiptLineView): DraftLine => ({
  key: newKey(), purchaseOrderLineId: l.purchaseOrderLineId, productId: l.productId,
  productLabel: [l.productCode, l.productName].filter(Boolean).join(' '), packUnitId: l.packUnitId, batchNo: l.batchNo,
  mfgDate: l.mfgDate, expiryDate: l.expiryDate, mrp: l.mrp, qty: l.qty, freeQty: l.freeQty || undefined, rate: l.rate,
  discountPercent: l.discountPercent || undefined,
})

/** What is still outstanding on each order line (received counts paid + free): paid first, the rest as free. */
const outstanding = (po: OrderView): DraftLine[] => (po.lines ?? []).flatMap((l) => {
  const remaining = (l.qty ?? 0) + (l.freeQty ?? 0) - (l.receivedQty ?? 0)
  if (remaining <= 0) return []
  const qty = Math.max(0, Math.min(l.qty ?? 0, remaining))
  return [{ key: newKey(), purchaseOrderLineId: l.id, productId: l.productId,
    productLabel: [l.productCode, l.productName].filter(Boolean).join(' '), packUnitId: l.packUnitId, qty,
    freeQty: remaining - qty || undefined, rate: l.rate, discountPercent: l.discountPercent || undefined }]
})

export function GoodsReceiptEditPage() {
  const { t } = useTranslation()
  const params = useParams()
  const [search] = useSearchParams()
  const locationId = Number(params.locationId)
  const receiptId = params.receiptId ? Number(params.receiptId) : undefined
  const existing = useReceipt(locationId, receiptId ?? 0)

  if (receiptId != null) {
    if (existing.isLoading) return <Spin />
    if (existing.error || !existing.data) return <Alert type="error" showIcon message={t(errorMessageKey(existing.error))} />
    return <Editor key={receiptId} locationId={locationId} receipt={existing.data} />
  }
  const po = search.get('po')
  return <Editor locationId={locationId} initialOrderId={po ? Number(po) : undefined} />
}

function Editor({ locationId, receipt, initialOrderId }: { locationId: number; receipt?: ReceiptView; initialOrderId?: number }) {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const create = useCreateReceipt(locationId)
  const update = useUpdateReceipt(locationId)
  const [supplierId, setSupplierId] = useState<number | undefined>(receipt?.supplierId)
  const [supplierLabel, setSupplierLabel] = useState<string | undefined>(receipt?.supplierName)
  const [orderId, setOrderId] = useState<number | undefined>(receipt?.purchaseOrderId ?? initialOrderId)
  const [invoiceNo, setInvoiceNo] = useState(receipt?.supplierInvoiceNo ?? '')
  const [invoiceDate, setInvoiceDate] = useState(receipt?.supplierInvoiceDate ?? todayInNepal())
  const [note, setNote] = useState(receipt?.note ?? '')
  const [lines, setLines] = useState<DraftLine[]>(() => (receipt?.lines?.length ? receipt.lines.map(fromView) : [{ key: newKey() }]))
  const [prefilledFor, setPrefilledFor] = useState<number | undefined>(receipt?.purchaseOrderId)
  const [problem, setProblem] = useState<unknown>()
  const order = useOrder(locationId, orderId ?? 0)
  const open = useOpenOrders(locationId)

  // Choosing an order fills supplier + outstanding lines once (state adjusted during render, not in an effect)
  if (order.data && orderId != null && order.data.id === orderId && prefilledFor !== orderId) {
    setPrefilledFor(orderId)
    setSupplierId(order.data.supplierId)
    setSupplierLabel(order.data.supplierName)
    const rest = outstanding(order.data)
    setLines(rest.length ? rest : [{ key: newKey() }])
  }

  const change = (key: string, patch: Partial<DraftLine>) =>
    setLines((all) => all.map((l) => (l.key === key ? { ...l, ...patch } : l)))

  const orderOptions = open.items
    .filter((o) => supplierId == null || orderId != null || o.supplierId === supplierId)
    .map((o) => ({ value: o.id ?? 0, label: `${o.docNo ?? ''} · ${o.supplierName ?? ''}` }))
  if (orderId != null && !orderOptions.some((o) => o.value === orderId)) {
    orderOptions.unshift({ value: orderId, label: receipt?.purchaseOrderNo ?? order.data?.docNo ?? `#${orderId}` })
  }

  const save = () => {
    setProblem(undefined)
    const body = {
      supplierId, purchaseOrderId: orderId, supplierInvoiceNo: invoiceNo, supplierInvoiceDate: invoiceDate || undefined,
      note: note.trim() || undefined,
      lines: lines.map((l) => ({ purchaseOrderLineId: l.purchaseOrderLineId, productId: l.productId, packUnitId: l.packUnitId,
        batchNo: l.batchNo?.trim() || undefined, mfgDate: l.mfgDate || undefined, expiryDate: l.expiryDate || undefined,
        mrp: l.mrp, qty: l.qty, freeQty: l.freeQty, rate: l.rate, discountPercent: l.discountPercent })),
    }
    const done = (saved: ReceiptView) => navigate(`/goods-receipts/${locationId}/${saved.id}`)
    if (receipt) update.mutate({ id: receipt.id ?? 0, body: { ...body, version: receipt.version ?? 0 } }, { onSuccess: done, onError: setProblem })
    else create.mutate(body, { onSuccess: done, onError: setProblem })
  }

  return (
    <Card title={receipt ? t('goodsReceipts.editTitle') : t('goodsReceipts.new')}
      extra={<Link to="/goods-receipts">{t('goodsReceipts.back')}</Link>}>
      <ProcurementProblem error={problem} />
      <Space wrap style={{ marginBottom: 12 }}>
        <Select<number> allowClear aria-label={t('goodsReceipts.againstOrder')} placeholder={t('goodsReceipts.againstOrder')}
          style={{ width: 300 }} value={orderId} options={orderOptions} loading={open.loading}
          onChange={(id) => { setOrderId(id); if (id == null) setPrefilledFor(undefined) }} />
        <SupplierSelect value={supplierId} label={supplierLabel} disabled={orderId != null}
          onChange={(id, label) => { setSupplierId(id); setSupplierLabel(label) }} />
      </Space>
      <Space wrap style={{ marginBottom: 12 }}>
        <Input aria-label={t('goodsReceipts.fields.invoiceNo')} placeholder={t('goodsReceipts.fields.invoiceNo')} maxLength={50}
          style={{ width: 220 }} value={invoiceNo} onChange={(e) => setInvoiceNo(e.target.value)} />
        <Input type="date" aria-label={t('goodsReceipts.fields.invoiceDate')} style={{ width: 170 }}
          value={invoiceDate} onChange={(e) => setInvoiceDate(e.target.value)} />
      </Space>
      {orderId != null ? <Typography.Paragraph type="secondary">{t('goodsReceipts.prefillHint')}</Typography.Paragraph> : null}

      {lines.map((line, i) => (
        <LineRow key={line.key} index={i} line={line} linked={line.purchaseOrderLineId != null}
          onChange={(p) => change(line.key, p)}
          onRemove={lines.length > 1 ? () => setLines((all) => all.filter((l) => l.key !== line.key)) : undefined} />
      ))}
      <Button style={{ marginBottom: 16 }} onClick={() => setLines((all) => [...all, { key: newKey() }])}>{t('purchaseOrders.addLine')}</Button>
      <Typography.Paragraph type="secondary">{t('goodsReceipts.vatNote')}</Typography.Paragraph>

      <Input.TextArea aria-label={t('goodsReceipts.fields.note')} placeholder={t('goodsReceipts.fields.note')} maxLength={500}
        rows={2} value={note} onChange={(e) => setNote(e.target.value)} style={{ marginBottom: 16 }} />
      <Button type="primary" loading={create.isPending || update.isPending} onClick={save}>{t('goodsReceipts.save')}</Button>
    </Card>
  )
}

/** A line linked to an order line keeps its product and pack (only quantities, batch and prices are typed). */
function LineRow({ index, line, linked, onChange, onRemove }: {
  index: number; line: DraftLine; linked: boolean; onChange: (p: Partial<DraftLine>) => void; onRemove?: () => void
}) {
  const { t } = useTranslation()
  const net = lineNet(line.qty, line.rate, line.discountPercent)
  return (
    <Space wrap align="start" style={{ display: 'flex', marginBottom: 12 }}>
      <Typography.Text strong style={{ display: 'inline-block', width: 24, paddingTop: 5 }}>{index + 1}</Typography.Text>
      <ProductSearch value={line.productId} label={line.productLabel} disabled={linked}
        onChange={(productId, productLabel) => onChange({ productId, productLabel, packUnitId: undefined })} />
      <PackSelect productId={line.productId} value={line.packUnitId} disabled={linked} onChange={(packUnitId) => onChange({ packUnitId })} />
      <Input aria-label={t('goodsReceipts.fields.batchNo')} placeholder={t('goodsReceipts.fields.batchNo')} maxLength={30}
        style={{ width: 130 }} value={line.batchNo} onChange={(e) => onChange({ batchNo: e.target.value })} />
      <Input type="date" aria-label={t('goodsReceipts.fields.mfgDate')} style={{ width: 150 }}
        value={line.mfgDate ?? ''} onChange={(e) => onChange({ mfgDate: e.target.value })} />
      <Input type="date" aria-label={t('goodsReceipts.fields.expiryDate')} style={{ width: 150 }}
        value={line.expiryDate ?? ''} onChange={(e) => onChange({ expiryDate: e.target.value })} />
      <InputNumber<number> aria-label={t('goodsReceipts.fields.mrp')} placeholder={t('goodsReceipts.fields.mrp')} min={0}
        style={{ width: 110 }} value={line.mrp} onChange={(v) => onChange({ mrp: v ?? undefined })} />
      <InputNumber<number> aria-label={t('purchaseOrders.fields.qty')} placeholder={t('purchaseOrders.fields.qty')} min={0}
        style={{ width: 90 }} value={line.qty} onChange={(v) => onChange({ qty: v ?? undefined })} />
      <InputNumber<number> aria-label={t('purchaseOrders.fields.freeQty')} placeholder={t('purchaseOrders.fields.freeQty')} min={0}
        style={{ width: 80 }} value={line.freeQty} onChange={(v) => onChange({ freeQty: v ?? undefined })} />
      <InputNumber<number> aria-label={t('purchaseOrders.fields.rate')} placeholder={t('purchaseOrders.fields.rate')} min={0}
        style={{ width: 110 }} value={line.rate} onChange={(v) => onChange({ rate: v ?? undefined })} />
      <InputNumber<number> aria-label={t('purchaseOrders.fields.discount')} placeholder={t('purchaseOrders.fields.discount')}
        min={0} max={100} style={{ width: 80 }} value={line.discountPercent} onChange={(v) => onChange({ discountPercent: v ?? undefined })} />
      <Typography.Text style={{ display: 'inline-block', minWidth: 110, paddingTop: 5, textAlign: 'right' }}>
        {net == null ? '' : `${t('purchaseOrders.fields.net')}: ${formatMoney(net)}`}
      </Typography.Text>
      {onRemove ? <Button onClick={onRemove}>{t('purchaseOrders.removeLine')}</Button> : null}
    </Space>
  )
}