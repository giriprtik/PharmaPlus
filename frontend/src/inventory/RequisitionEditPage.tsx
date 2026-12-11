import { Button, Input, InputNumber, Select, Space, Table, Typography } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate, useParams } from 'react-router'
import { useProduct } from '../catalog/catalogApi'
import { ProductSearch } from '../procurement/pickers'
import { useCreateRequisition } from './requisitionApi'
import { usePeerLocations } from './transferApi'
import { TransferProblem } from './TransferProblem'

interface Row { key: string; productId?: number; label?: string; packUnitId?: number; qty?: number }
let seq = 0
const newRow = (): Row => ({ key: `q${++seq}` })

/** Any active pack; the default sale pack (or the only one) is picked automatically. */
function PackPick({ productId, value, onChange }: { productId?: number; value?: number; onChange: (id: number) => void }) {
  const { t } = useTranslation()
  const product = useProduct(productId)
  const packs = (product.data?.packs ?? []).filter((p) => p.active)
  const preferred = packs.find((p) => p.defaultSale) ?? (packs.length === 1 ? packs[0] : undefined)
  if (value == null && preferred?.id != null) queueMicrotask(() => onChange(preferred.id as number))
  return (
    <Select<number> aria-label={t('requisitions.columns.pack')} style={{ width: 150 }} disabled={productId == null} value={value}
      onChange={onChange} loading={product.isFetching}
      options={packs.map((p) => ({ value: p.id ?? 0, label: `${p.name} × ${p.baseQty}` }))} />
  )
}

export function RequisitionEditPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const { locationId = '0' } = useParams()
  const loc = Number(locationId)
  const peers = usePeerLocations(loc)
  const create = useCreateRequisition(loc)
  const [supplier, setSupplier] = useState<number>()
  const [note, setNote] = useState('')
  const [rows, setRows] = useState<Row[]>([newRow()])
  const [error, setError] = useState<unknown>()
  const set = (key: string, patch: Partial<Row>) => setRows((rs) => rs.map((r) => (r.key === key ? { ...r, ...patch } : r)))
  const suppliers = (peers.data ?? []).filter((p) => !['IN_TRANSIT', 'DISPOSAL', 'QUARANTINE'].includes(p.type ?? ''))

  async function save() {
    setError(undefined)
    try {
      const saved = await create.mutateAsync({ supplyingLocationId: supplier, note,
        lines: rows.filter((r) => r.productId != null && (r.qty ?? 0) > 0)
          .map((r) => ({ productId: r.productId, packUnitId: r.packUnitId, qty: r.qty })) })
      navigate(`/requisitions/${loc}/${saved.id}`)
    } catch (e) {
      setError(e)
    }
  }

  return (
    <div>
      <Typography.Title level={3}>{t('requisitions.newTitle')}</Typography.Title>
      <TransferProblem error={error} />
      <Space style={{ marginBottom: 12 }} wrap>
        <Select<number> aria-label={t('requisitions.columns.supplier')} placeholder={t('requisitions.columns.supplier')} style={{ width: 320 }}
          value={supplier} onChange={setSupplier} loading={peers.isLoading} showSearch optionFilterProp="label"
          options={suppliers.map((p) => ({ value: p.id ?? 0, label: `${p.name} · ${p.branchName}` }))} />
        <Input aria-label={t('requisitions.note')} placeholder={t('requisitions.note')} maxLength={200} style={{ width: 320 }}
          value={note} onChange={(e) => setNote(e.target.value)} />
      </Space>
      <Table<Row> rowKey="key" size="small" pagination={false} dataSource={rows}
        columns={[
          { title: t('requisitions.columns.product'), render: (_: unknown, r) => (
            <ProductSearch value={r.productId} label={r.label} onChange={(pid, label) => set(r.key, { productId: pid, label, packUnitId: undefined })} />) },
          { title: t('requisitions.columns.pack'), render: (_: unknown, r) => (
            <PackPick productId={r.productId} value={r.packUnitId} onChange={(id) => set(r.key, { packUnitId: id })} />) },
          { title: t('requisitions.columns.qty'), width: 130, render: (_: unknown, r) => (
            <InputNumber aria-label={t('requisitions.columns.qty')} min={0} value={r.qty} onChange={(v) => set(r.key, { qty: v ?? undefined })} />) },
          { width: 60, render: (_: unknown, r) => (
            <Button type="text" danger aria-label={t('requisitions.remove')} onClick={() => setRows((rs) => rs.filter((x) => x.key !== r.key))}>✕</Button>) },
        ]} />
      <Space style={{ marginTop: 12 }}>
        <Button onClick={() => setRows((rs) => [...rs, newRow()])}>{t('requisitions.addLine')}</Button>
        <Button type="primary" disabled={supplier == null} loading={create.isPending} onClick={save}>{t('requisitions.save')}</Button>
        <Button onClick={() => navigate(-1)}>{t('requisitions.back')}</Button>
      </Space>
    </div>
  )
}