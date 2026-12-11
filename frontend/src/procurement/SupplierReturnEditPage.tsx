import { Alert, Button, Input, InputNumber, Select, Space, Spin, Table, Typography } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate, useParams, useSearchParams } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { ProcurementProblem } from './ProcurementProblem'
import { useCreateSupplierReturn, useReceiptReturnable, useSupplierReturn, useUpdateSupplierReturn, type ReturnableReceiptLine } from './procurementApi'

interface Pick { qty?: number; from?: number }

/** New (from ?receiptId=) or edit (draft). The receipt decides what can go back; posting re-checks everything. */
export function SupplierReturnEditPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const { locationId = '0', returnId } = useParams()
  const [search] = useSearchParams()
  const loc = Number(locationId)
  const editing = useSupplierReturn(loc, Number(returnId ?? 0))
  const receiptId = editing.data?.goodsReceiptId ?? Number(search.get('receiptId') ?? 0)
  const returnable = useReceiptReturnable(loc, receiptId)
  const create = useCreateSupplierReturn(loc)
  const update = useUpdateSupplierReturn(loc)
  const [picks, setPicks] = useState<Record<number, Pick>>()
  const [reason, setReason] = useState<string>()
  const [error, setError] = useState<unknown>()

  if (returnId && editing.isLoading) return <Spin />
  if (returnable.isLoading) return <Spin />
  if (returnable.error || !returnable.data) return <Alert type="error" showIcon message={t(errorMessageKey(returnable.error))} />
  const r = returnable.data
  // first render of an edit: start from the saved draft
  const current: Record<number, Pick> = picks ?? Object.fromEntries((editing.data?.lines ?? [])
    .map((l) => [l.goodsReceiptLineId ?? 0, { qty: l.qty, from: l.fromLocationId }]))
  const currentReason = reason ?? editing.data?.reason ?? ''
  const set = (id: number, patch: Pick) => setPicks({ ...current, [id]: { ...current[id], ...patch } })
  const fromOptions = [{ value: loc, label: t('supplierReturns.fromShop') },
    ...(r.quarantineLocationId != null ? [{ value: r.quarantineLocationId, label: t('supplierReturns.fromQuarantine') }] : [])]

  async function save() {
    setError(undefined)
    const lines = Object.entries(current).filter(([, p]) => (p.qty ?? 0) > 0)
      .map(([id, p]) => ({ goodsReceiptLineId: Number(id), qty: p.qty, fromLocationId: p.from ?? loc }))
    try {
      const saved = editing.data?.id
        ? await update.mutateAsync({ id: editing.data.id, body: { reason: currentReason, lines, version: editing.data.version ?? 0 } })
        : await create.mutateAsync({ goodsReceiptId: receiptId, reason: currentReason, lines })
      navigate(`/supplier-returns/${loc}/${saved.id}`)
    } catch (e) {
      setError(e)
    }
  }

  return (
    <div>
      <Typography.Title level={3}>{t('supplierReturns.editTitle', { receipt: r.docNo, supplier: r.supplierName })}</Typography.Title>
      <ProcurementProblem error={error} />
      <Table<ReturnableReceiptLine> rowKey="goodsReceiptLineId" size="small" pagination={false} dataSource={r.lines ?? []}
        columns={[
          { title: t('supplierReturns.columns.product'), render: (_: unknown, l) => (
            <div>{l.productName}<br /><Typography.Text type="secondary" style={{ fontSize: 12 }}>{l.batchNo} · {l.expiryDate ?? '—'}</Typography.Text></div>) },
          { title: t('supplierReturns.columns.received'), render: (_: unknown, l) => `${l.receivedQty} ${l.packName}` },
          { title: t('supplierReturns.columns.canReturn'), dataIndex: 'returnableQty' },
          { title: t('supplierReturns.columns.onHand'), render: (_: unknown, l) =>
              r.quarantineLocationId != null ? `${l.onHandHere} / ${l.onHandQuarantine}` : `${l.onHandHere}` },
          { title: t('supplierReturns.columns.qty'), width: 120, render: (_: unknown, l) => (
            <InputNumber aria-label={t('supplierReturns.columns.qty')} min={0} max={l.returnableQty}
              disabled={(l.returnableQty ?? 0) <= 0} value={current[l.goodsReceiptLineId ?? 0]?.qty}
              onChange={(v) => set(l.goodsReceiptLineId ?? 0, { qty: v ?? undefined })} />) },
          { title: t('supplierReturns.columns.from'), width: 170, render: (_: unknown, l) => (
            <Select<number> aria-label={t('supplierReturns.columns.from')} style={{ width: 150 }}
              value={current[l.goodsReceiptLineId ?? 0]?.from ?? loc} options={fromOptions}
              onChange={(from) => set(l.goodsReceiptLineId ?? 0, { from })} />) },
        ]} />
      <Space style={{ marginTop: 16 }}>
        <Input aria-label={t('supplierReturns.reason')} placeholder={t('supplierReturns.reason')} maxLength={200} style={{ width: 360 }}
          value={currentReason} onChange={(e) => setReason(e.target.value)} />
        <Button type="primary" loading={create.isPending || update.isPending} onClick={save}>{t('supplierReturns.saveDraft')}</Button>
        <Button onClick={() => navigate(-1)}>{t('supplierReturns.back')}</Button>
      </Space>
      {r.quarantineLocationId != null && <Typography.Paragraph type="secondary" style={{ marginTop: 8 }}>{t('supplierReturns.onHandHint')}</Typography.Paragraph>}
    </div>
  )
}