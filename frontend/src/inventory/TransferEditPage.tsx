import { Alert, Button, Input, InputNumber, Select, Space, Spin, Table, Typography } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate, useParams } from 'react-router'
import { ProductSearch } from '../procurement/pickers'
import { useBatches } from './inventoryApi'
import { TransferProblem } from './TransferProblem'
import { useCreateTransfer, usePeerLocations, useTransfer, useUpdateTransfer } from './transferApi'

interface Row { key: string; productId?: number; label?: string; batchId?: number; qty?: number }
let seq = 0
const newRow = (): Row => ({ key: `r${++seq}` })

/** Lines are batches at the source; quantities in base units (as on the stock page). */
function BatchPick({ locationId, productId, value, onChange }: {
  locationId: number; productId?: number; value?: number; onChange: (id: number, available: number) => void
}) {
  const { t } = useTranslation()
  const batches = useBatches(locationId, productId)
  return (
    <Select<number> aria-label={t('transfers.columns.batch')} style={{ width: 230 }} disabled={productId == null} value={value}
      loading={batches.isFetching} onChange={(id) => onChange(id, (batches.data ?? []).find((b) => b.batchId === id)?.available ?? 0)}
      options={(batches.data ?? []).filter((b) => (b.onHand ?? 0) > 0).map((b) => ({
        value: b.batchId ?? 0, label: `${b.batchNo} · ${b.expiryDate ?? '—'} · ${b.available}` }))} />
  )
}

export function TransferEditPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const { locationId = '0', id } = useParams()
  const loc = Number(locationId)
  const editing = useTransfer(loc, Number(id ?? 0))
  const peers = usePeerLocations(loc)
  const create = useCreateTransfer(loc)
  const update = useUpdateTransfer(loc)
  const [to, setTo] = useState<number>()
  const [note, setNote] = useState<string>()
  const [rows, setRows] = useState<Row[]>()
  const [error, setError] = useState<unknown>()

  if (id && editing.isLoading) return <Spin />
  const e = editing.data
  const current: Row[] = rows ?? (e?.lines ?? []).map((l) => ({ key: `e${l.id}`, productId: l.productId, label: l.productName, batchId: l.batchId, qty: l.qty }))
  const shown = current.length ? current : [newRow()]
  const destination = to ?? e?.toLocationId
  const set = (key: string, patch: Partial<Row>) => setRows(shown.map((r) => (r.key === key ? { ...r, ...patch } : r)))
  const destinations = (peers.data ?? []).filter((p) => p.type !== 'IN_TRANSIT' && p.type !== 'DISPOSAL')

  async function save() {
    setError(undefined)
    const lines = shown.filter((r) => r.batchId != null && (r.qty ?? 0) > 0).map((r) => ({ batchId: r.batchId, qty: r.qty }))
    try {
      const saved = e?.id
        ? await update.mutateAsync({ id: e.id, body: { note: note ?? e.note, lines, version: e.version ?? 0 } })
        : await create.mutateAsync({ toLocationId: destination, note, lines })
      navigate(`/transfers/${loc}/${saved.id}`)
    } catch (err) {
      setError(err)
    }
  }

  return (
    <div>
      <Typography.Title level={3}>{e ? t('transfers.editTitle') : t('transfers.newTitle')}</Typography.Title>
      <TransferProblem error={error} />
      <Space style={{ marginBottom: 12 }} wrap>
        <Select<number> aria-label={t('transfers.columns.to')} placeholder={t('transfers.columns.to')} style={{ width: 320 }}
          value={destination} disabled={!!e} loading={peers.isLoading} onChange={setTo} showSearch optionFilterProp="label"
          options={destinations.map((p) => ({ value: p.id ?? 0, label: `${p.name} · ${p.branchName}` }))} />
        <Input aria-label={t('transfers.note')} placeholder={t('transfers.note')} maxLength={200} style={{ width: 320 }}
          value={note ?? e?.note ?? ''} onChange={(ev) => setNote(ev.target.value)} />
      </Space>
      {destination != null && destinations.find((p) => p.id === destination)?.branchId !== undefined && (
        <Alert type="info" showIcon style={{ marginBottom: 12 }} message={t('transfers.kindHint')} />)}
      <Table<Row> rowKey="key" size="small" pagination={false} dataSource={shown}
        columns={[
          { title: t('transfers.columns.product'), render: (_: unknown, r) => (
            <ProductSearch value={r.productId} label={r.label}
              onChange={(pid, label) => set(r.key, { productId: pid, label, batchId: undefined, qty: undefined })} />) },
          { title: t('transfers.columns.batch'), render: (_: unknown, r) => (
            <BatchPick locationId={loc} productId={r.productId} value={r.batchId} onChange={(bid) => set(r.key, { batchId: bid })} />) },
          { title: t('transfers.columns.qty'), width: 130, render: (_: unknown, r) => (
            <InputNumber aria-label={t('transfers.columns.qty')} min={0} value={r.qty} onChange={(v) => set(r.key, { qty: v ?? undefined })} />) },
          { width: 60, render: (_: unknown, r) => (
            <Button type="text" danger aria-label={t('transfers.remove')} onClick={() => setRows(shown.filter((x) => x.key !== r.key))}>✕</Button>) },
        ]} />
      <Space style={{ marginTop: 12 }}>
        <Button onClick={() => setRows([...shown, newRow()])}>{t('transfers.addLine')}</Button>
        <Button type="primary" disabled={destination == null} loading={create.isPending || update.isPending} onClick={save}>
          {t('transfers.saveDraft')}
        </Button>
        <Button onClick={() => navigate(-1)}>{t('transfers.back')}</Button>
      </Space>
    </div>
  )
}