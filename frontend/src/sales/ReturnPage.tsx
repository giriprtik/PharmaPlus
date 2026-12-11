import { Alert, Button, Card, Input, InputNumber, Radio, Select, Space, Spin, Table, Tag, Typography } from 'antd'
import { useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate, useParams } from 'react-router'
import { ApiError } from '../api/errors'
import { errorMessageKey } from '../api/errorMessage'
import { OverrideModal } from './OverrideModal'
import { SalesProblem } from './SalesProblem'
import { money, useCompleteReturn, useReturnable, useReturnQuote, type RefundView, type ReturnableLine, type ReturnRequest } from './salesApi'
import { useDebounced } from './useDebounced'
import { useViolationLabel } from './violations'

type Destination = 'RESTOCK' | 'QUARANTINE'
interface Pick { qty?: number; destination: Destination }
type Detail = { code?: string; action?: string }
const detailOf = (e: unknown): Detail | undefined => (e instanceof ApiError ? (e.problem as unknown as Detail) : undefined)

/** ADR-024: return items from one invoice. The server prices the refund; this screen only picks lines. */
export function ReturnPage() {
  const { t } = useTranslation()
  const label = useViolationLabel()
  const navigate = useNavigate()
  const { locationId = '0', invoiceId = '0' } = useParams()
  const loc = Number(locationId)
  const inv = Number(invoiceId)
  const returnable = useReturnable(loc, inv)
  const [clientRef] = useState(() => crypto.randomUUID())
  const [picks, setPicks] = useState<Record<number, Pick>>({})
  const [reason, setReason] = useState('')
  const [refundMode, setRefundMode] = useState<'asPaid' | 'cash'>('asPaid')
  const [token, setToken] = useState<string>()
  const [approving, setApproving] = useState(false)
  const [error, setError] = useState<unknown>()
  const complete = useCompleteReturn(loc)

  const draft = useMemo<ReturnRequest>(() => ({
    clientRef, invoiceId: inv, reason: reason.trim() || undefined,
    lines: Object.entries(picks).filter(([, p]) => (p.qty ?? 0) > 0)
      .map(([id, p]) => ({ invoiceLineId: Number(id), qty: p.qty, destination: p.destination })),
    refunds: [],
  }), [clientRef, inv, reason, picks])
  const quoted = useDebounced(draft, 300)
  const quote = useReturnQuote(loc, quoted, (quoted.lines?.length ?? 0) > 0)
  const q = quote.data
  const total = q?.totals?.total ?? 0
  const refunds: RefundView[] = refundMode === 'cash' ? [{ method: 'CASH', amount: total }] : (q?.proposedRefunds ?? [])
  const ready = quoted === draft && !quote.isFetching && q != null && (q.problems?.length ?? 0) === 0 && total > 0 && !!draft.reason

  async function submit(withToken = token) {
    setError(undefined)
    try {
      const cn = await complete.mutateAsync({ ...draft, refunds, overrideToken: withToken })
      navigate(`/sales/returns/${loc}/${cn.id}`)
    } catch (e) {
      const d = detailOf(e)
      if (d?.code === 'OVERRIDE_REQUIRED' && d.action === 'RETURN') setApproving(true)
      else setError(e)            // same clientRef: Complete again is safe (R2)
    }
  }

  if (returnable.isLoading) return <Spin />
  if (returnable.error || !returnable.data) return <Alert type="error" showIcon message={t(errorMessageKey(returnable.error))} />
  const r = returnable.data
  const set = (id: number, patch: Partial<Pick>) =>
    setPicks((ps) => ({ ...ps, [id]: { ...(ps[id] ?? { destination: 'RESTOCK' as const }), ...patch } }))
  const lineProblems = (id: number) => {
    const n = (quoted.lines ?? []).findIndex((l) => l.invoiceLineId === id) + 1
    return n > 0 ? (q?.problems ?? []).filter((p) => p.line === n).map((p) => label(p.code ?? '')) : []
  }

  return (
    <div>
      <Space style={{ marginBottom: 16, justifyContent: 'space-between', width: '100%' }}>
        <Typography.Title level={3} style={{ margin: 0 }}>{t('sales.returns.title', { docNo: r.invoiceDocNo })}</Typography.Title>
        <Button onClick={() => navigate(`/sales/invoices/${loc}/${inv}`)}>{t('sales.returns.back')}</Button>
      </Space>
      {!r.withinWindow && <Alert type="warning" showIcon style={{ marginBottom: 12 }} message={t('sales.returns.outsideWindow', { days: r.windowDays })} />}
      {(r.returns ?? []).length > 0 && (
        <Alert type="info" showIcon style={{ marginBottom: 12 }} message={t('sales.returns.earlier')}
          description={(r.returns ?? []).map((x) => `${x.docNo} · ${x.returnDate} · ${money(x.total)}`).join('  |  ')} />)}
      <SalesProblem error={error} />

      <Table<ReturnableLine> rowKey="invoiceLineId" size="small" pagination={false} dataSource={r.lines ?? []}
        columns={[
          { title: t('sales.pos.columns.product'), render: (_: unknown, l) => (
            <div>
              <div>{l.productName} {l.prescriptionRequired && <Tag color="purple">Rx</Tag>} {l.controlled && <Tag color="red">{t('sales.returns.controlled')}</Tag>}</div>
              <Typography.Text type="secondary" style={{ fontSize: 12 }}>{l.batchNo} · {l.expiryDate ?? '—'} {l.expired && <Tag color="volcano">{t('sales.returns.expired')}</Tag>}</Typography.Text>
              {lineProblems(l.invoiceLineId ?? 0).map((p) => <div key={p}><Typography.Text type="danger" style={{ fontSize: 12 }}>{p}</Typography.Text></div>)}
            </div>) },
          { title: t('sales.returns.sold'), render: (_: unknown, l) => `${l.qtySold} ${l.packName}` },
          { title: t('sales.returns.left'), render: (_: unknown, l) => l.qtyReturnable },
          { title: t('sales.returns.qty'), width: 120, render: (_: unknown, l) => (
            <InputNumber aria-label={t('sales.returns.qty')} min={0} max={l.qtyReturnable} disabled={(l.qtyReturnable ?? 0) <= 0}
              value={picks[l.invoiceLineId ?? 0]?.qty} onChange={(v) => set(l.invoiceLineId ?? 0, { qty: v ?? undefined })} />) },
          { title: t('sales.returns.destination'), width: 170, render: (_: unknown, l) => (
            <Select<Destination> aria-label={t('sales.returns.destination')} style={{ width: 150 }}
              value={l.expired ? 'QUARANTINE' : picks[l.invoiceLineId ?? 0]?.destination ?? 'RESTOCK'} disabled={l.expired}
              onChange={(destination) => set(l.invoiceLineId ?? 0, { destination })}
              options={[{ value: 'RESTOCK', label: t('sales.returns.restock') },
                { value: 'QUARANTINE', label: t('sales.returns.quarantine'), disabled: !r.quarantineAvailable }]} />) },
        ]} />

      <Card style={{ marginTop: 16, maxWidth: 520, marginLeft: 'auto' }}>
        <Input aria-label={t('sales.returns.reason')} placeholder={t('sales.returns.reason')} maxLength={200}
          value={reason} onChange={(e) => setReason(e.target.value)} style={{ marginBottom: 12 }} />
        {(q?.problems ?? []).filter((p) => !p.line).map((p) => (
          <Alert key={p.code} type="warning" showIcon style={{ marginBottom: 8 }} message={label(p.code ?? '')} />))}
        <Typography.Title level={4} style={{ display: 'flex', justifyContent: 'space-between' }}>
          <span>{t('sales.returns.refundTotal')}</span><span>{money(total)}</span>
        </Typography.Title>
        {q?.approvalRequired && <Tag color="orange" style={{ marginBottom: 8 }}>{t('sales.pos.approvalNeeded')}</Tag>}
        <Radio.Group value={refundMode} onChange={(e) => setRefundMode(e.target.value)} style={{ display: 'block', marginBottom: 8 }}>
          <Radio value="asPaid">{t('sales.returns.asPaid')}</Radio>
          <Radio value="cash">{t('sales.returns.allCash')}</Radio>
        </Radio.Group>
        {refunds.map((x) => (
          <div key={x.method} style={{ display: 'flex', justifyContent: 'space-between' }}>
            <span>{t(`sales.payment.methods.${(x.method ?? 'CASH') as 'CASH' | 'CARD' | 'QR'}`)}</span><span>{money(x.amount)}</span>
          </div>))}
        <Button type="primary" block style={{ marginTop: 12 }} disabled={!ready} loading={complete.isPending} onClick={() => void submit()}>
          {t('sales.returns.complete')}
        </Button>
      </Card>

      {approving && (
        <OverrideModal action="RETURN" targetRef={`RETURN:${clientRef}`} locationId={loc}
          onCancel={() => setApproving(false)}
          onApproved={(tok) => { setToken(tok); setApproving(false); void submit(tok) }} />)}
    </div>
  )
}