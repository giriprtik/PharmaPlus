import { Alert, Button, Card, Input, InputNumber, Select, Space, Spin, Typography } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useParams, useSearchParams } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { useProducts } from '../catalog/catalogApi'
import { formatQty } from './format'
import { type AdjustmentReason, type Direction, type DocumentLine, type DocumentType, type LineRequest,
  type StockDocumentView, REASONS_BY_DIRECTION, useBatches, useCreateDocument, useStockDocument,
  useUpdateDocument } from './inventoryApi'
import { ProblemAlert } from './ProblemAlert'

interface DraftLine {
  key: string
  productId?: number
  productLabel?: string
  batchId?: number
  batchNo?: string
  mfgDate?: string
  expiryDate?: string
  direction?: Direction
  qty?: number
  reason?: AdjustmentReason
  note?: string
}

let seq = 0
const newKey = () => `line-${++seq}`
const emptyLine = (type: DocumentType): DraftLine => ({ key: newKey(), direction: type === 'OPENING' ? 'IN' : 'OUT' })

const fromView = (l: DocumentLine): DraftLine => ({
  key: newKey(), productId: l.productId, productLabel: [l.productCode, l.productName].filter(Boolean).join(' '),
  batchId: l.batchId, batchNo: l.batchNo, mfgDate: l.mfgDate, expiryDate: l.expiryDate, direction: l.direction,
  qty: l.qty, reason: l.reason, note: l.note,
})

/** Only what each document type accepts (S14): opening sends batch details, adjustments send the batch id. */
const toRequest = (type: DocumentType, l: DraftLine): LineRequest => type === 'OPENING'
  ? { productId: l.productId, batchNo: l.batchNo?.trim() || undefined, mfgDate: l.mfgDate || undefined,
      expiryDate: l.expiryDate || undefined, direction: 'IN', qty: l.qty }
  : { productId: l.productId, batchId: l.batchId, direction: l.direction, qty: l.qty, reason: l.reason,
      note: l.note?.trim() || undefined }

/** New draft (?type=OPENING|ADJUSTMENT) or edit an existing DRAFT. */
export function StockDocumentEditPage() {
  const { t } = useTranslation()
  const params = useParams()
  const [search] = useSearchParams()
  const locationId = Number(params.locationId)
  const documentId = params.documentId ? Number(params.documentId) : undefined
  const existing = useStockDocument(locationId, documentId ?? 0)

  if (documentId != null) {
    if (existing.isLoading) return <Spin />
    if (existing.error || !existing.data) return <Alert type="error" showIcon message={t(errorMessageKey(existing.error))} />
    if (existing.data.status !== 'DRAFT') return <Alert type="warning" showIcon message={t('inventory.documents.editor.notDraft')} />
    return <Editor key={documentId} locationId={locationId} type={existing.data.type ?? 'OPENING'} doc={existing.data} />
  }
  const type: DocumentType = search.get('type') === 'ADJUSTMENT' ? 'ADJUSTMENT' : 'OPENING'
  return <Editor key={type} locationId={locationId} type={type} />
}

function Editor({ locationId, type, doc }: { locationId: number; type: DocumentType; doc?: StockDocumentView }) {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const create = useCreateDocument(locationId)
  const update = useUpdateDocument(locationId)
  const [note, setNote] = useState(doc?.note ?? '')
  const [lines, setLines] = useState<DraftLine[]>(() => (doc?.lines?.length ? doc.lines.map(fromView) : [emptyLine(type)]))
  const [problem, setProblem] = useState<unknown>()
  const saving = create.isPending || update.isPending

  const change = (key: string, patch: Partial<DraftLine>) =>
    setLines((all) => all.map((l) => (l.key === key ? { ...l, ...patch } : l)))

  const save = () => {
    setProblem(undefined)
    const body = { note: note.trim() || undefined, lines: lines.map((l) => toRequest(type, l)) }
    const done = (saved: StockDocumentView) => navigate(`/stock/${locationId}/documents/${saved.id}`)
    if (doc) update.mutate({ id: doc.id ?? 0, body: { ...body, version: doc.version } }, { onSuccess: done, onError: setProblem })
    else create.mutate({ type, ...body }, { onSuccess: done, onError: setProblem })
  }

  const title = doc
    ? t('inventory.documents.editor.editTitle', { name: doc.docNo ?? t('inventory.documents.draftNo', { id: doc.id }) })
    : t(`inventory.documents.new.${type}`)

  return (
    <Card title={title} extra={<Link to="/stock/documents">{t('inventory.documents.back')}</Link>}>
      <Typography.Paragraph type="secondary">
        {type === 'OPENING' ? t('inventory.documents.editor.openingHint') : t('inventory.documents.editor.adjustmentHint')}
      </Typography.Paragraph>
      <ProblemAlert error={problem} />

      <Typography.Title level={5}>{t('inventory.documents.editor.lines')}</Typography.Title>
      {lines.map((line, index) => (
        <LineRow key={line.key} index={index} type={type} locationId={locationId} line={line}
          onChange={(patch) => change(line.key, patch)}
          onRemove={lines.length > 1 ? () => setLines((all) => all.filter((l) => l.key !== line.key)) : undefined} />
      ))}
      <Button style={{ marginBottom: 16 }} onClick={() => setLines((all) => [...all, emptyLine(type)])}>
        {t('inventory.documents.editor.addLine')}
      </Button>

      <Input.TextArea aria-label={t('inventory.documents.fields.note')} placeholder={t('inventory.documents.fields.note')}
        maxLength={500} rows={2} value={note} onChange={(e) => setNote(e.target.value)} style={{ marginBottom: 16 }} />
      <Button type="primary" loading={saving} onClick={save}>{t('inventory.documents.editor.save')}</Button>
    </Card>
  )
}

function LineRow({ index, type, locationId, line, onChange, onRemove }: {
  index: number
  type: DocumentType
  locationId: number
  line: DraftLine
  onChange: (patch: Partial<DraftLine>) => void
  onRemove?: () => void
}) {
  const { t } = useTranslation()
  return (
    <Space wrap align="start" style={{ display: 'flex', marginBottom: 12 }}>
      <Typography.Text strong style={{ display: 'inline-block', width: 24, paddingTop: 5 }}>{index + 1}</Typography.Text>
      <ProductPicker value={line.productId} label={line.productLabel}
        onChange={(productId, productLabel) => onChange({ productId, productLabel, batchId: undefined })} />

      {type === 'OPENING' ? (
        <>
          <Input aria-label={t('inventory.documents.editor.batchNo')} placeholder={t('inventory.documents.editor.batchNoHint')}
            style={{ width: 230 }} maxLength={40} value={line.batchNo} onChange={(e) => onChange({ batchNo: e.target.value })} />
          <Input type="date" aria-label={t('inventory.documents.editor.mfgDate')} style={{ width: 150 }}
            value={line.mfgDate ?? ''} onChange={(e) => onChange({ mfgDate: e.target.value })} />
          <Input type="date" aria-label={t('inventory.documents.editor.expiryDate')} style={{ width: 150 }}
            value={line.expiryDate ?? ''} onChange={(e) => onChange({ expiryDate: e.target.value })} />
        </>
      ) : (
        <>
          <BatchPicker locationId={locationId} productId={line.productId} value={line.batchId}
            onChange={(batchId) => onChange({ batchId })} />
          <Select<Direction> aria-label={t('inventory.documents.fields.direction')} style={{ width: 120 }}
            value={line.direction} options={(['OUT', 'IN'] as const).map((d) => ({ value: d, label: t(`inventory.documents.direction.${d}`) }))}
            onChange={(direction) => onChange({
              direction,
              reason: line.reason && REASONS_BY_DIRECTION[direction].includes(line.reason) ? line.reason : undefined,
            })} />
          <Select<AdjustmentReason> aria-label={t('inventory.documents.fields.reason')} style={{ width: 170 }}
            value={line.reason} onChange={(reason) => onChange({ reason })}
            options={REASONS_BY_DIRECTION[line.direction ?? 'OUT'].map((r) => ({ value: r, label: t(`inventory.documents.reason.${r}`) }))} />
          <Input aria-label={t('inventory.documents.editor.lineNote')} placeholder={t('inventory.documents.editor.lineNote')}
            style={{ width: 200 }} maxLength={200} value={line.note} onChange={(e) => onChange({ note: e.target.value })} />
        </>
      )}

      <InputNumber<number> aria-label={t('inventory.documents.fields.qty')} placeholder={t('inventory.documents.fields.qty')}
        min={0} style={{ width: 120 }} value={line.qty} onChange={(qty) => onChange({ qty: qty ?? undefined })} />
      {onRemove ? <Button onClick={onRemove}>{t('inventory.documents.editor.removeLine')}</Button> : null}
    </Space>
  )
}

/** Server-side search over active products; keeps the chosen one visible when it isn't in the current results. */
function ProductPicker({ value, label, onChange }: {
  value?: number
  label?: string
  onChange: (id: number, label: string) => void
}) {
  const { t } = useTranslation()
  const [q, setQ] = useState('')
  const products = useProducts({ q, active: true }, 0)
  const options = (products.data?.items ?? []).map((p) => ({ value: p.id ?? 0, label: `${p.code ?? ''} ${p.name ?? ''}` }))
  if (value != null && label && !options.some((o) => o.value === value)) options.unshift({ value, label })
  return (
    <Select<number> aria-label={t('inventory.documents.editor.product')} placeholder={t('inventory.documents.editor.searchProduct')}
      showSearch filterOption={false} onSearch={setQ} style={{ width: 280 }} value={value} options={options}
      loading={products.isFetching}
      onChange={(id) => onChange(id, options.find((o) => o.value === id)?.label ?? '')} />
  )
}

/** Adjustments touch an existing batch with stock here (FEFO order, expiry + on hand shown). */
function BatchPicker({ locationId, productId, value, onChange }: {
  locationId: number
  productId?: number
  value?: number
  onChange: (id: number) => void
}) {
  const { t } = useTranslation()
  const batches = useBatches(locationId, productId)
  return (
    <Select<number> aria-label={t('inventory.documents.editor.batch')} placeholder={t('inventory.documents.editor.chooseBatch')}
      style={{ width: 260 }} disabled={productId == null} value={value} onChange={onChange} loading={batches.isFetching}
      options={(batches.data ?? []).map((b) => ({
        value: b.batchId ?? 0,
        label: `${b.batchNo ?? ''} · ${b.expiryDate ?? '-'} · ${formatQty(b.onHand)}`,
      }))} />
  )
}