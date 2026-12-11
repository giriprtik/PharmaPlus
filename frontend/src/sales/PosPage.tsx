import { Alert, Button, Card, Col, Divider, Empty, Input, InputNumber, Result, Row, Select, Space, Table, Tag, Typography } from 'antd'
import { useEffect, useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../api/errors'
import { lookupBarcode, useProducts } from '../catalog/catalogApi'
import { useInventoryLocations } from '../inventory/inventoryApi'
import { addProduct, newCart, problemsByRow, removeLine, shortagesByRow, toRequest, updateLine, type Cart, type CartLine, type Tokens } from './cart'
import { OverrideModal } from './OverrideModal'
import { PaymentModal } from './PaymentModal'
import { SalePackSelect } from './SalePackSelect'
import { money, useCompleteSale, useQuote, type InvoiceView, type OverrideAction, type TenderRequest } from './salesApi'
import { useViolationLabel } from './violations'
import { PrintButton } from './PrintButton'

function useDebounced<T>(value: T, ms: number): T {
  const [v, setV] = useState(value)
  useEffect(() => {
    const id = setTimeout(() => setV(value), ms)
    return () => clearTimeout(id)
  }, [value, ms])
  return v
}

type Detail = { code?: string; action?: string }
const detailOf = (e: unknown): Detail | undefined => (e instanceof ApiError ? (e.problem as unknown as Detail) : undefined)
const isOverride = (a?: string): a is OverrideAction => a === 'DISCOUNT_ABOVE_LIMIT' || a === 'BELOW_COST_SALE'

/** ADR-023. The server prices everything; this screen only builds the cart and shows the quote. */
export function PosPage() {
  const { t } = useTranslation()
  const label = useViolationLabel()
  const locations = useInventoryLocations()
  const sellAt = (locations.data ?? []).filter((l) => l.allowsSale)
  const [chosen, setChosen] = useState<number>()
  const locationId = chosen ?? sellAt[0]?.id

  const [cart, setCart] = useState<Cart>(newCart)
  const [tokens, setTokens] = useState<Tokens>({})
  const [paying, setPaying] = useState(false)
  const [pending, setPending] = useState<TenderRequest[]>()
  const [overrideAction, setOverrideAction] = useState<OverrideAction>()
  const [error, setError] = useState<unknown>()
  const [receipt, setReceipt] = useState<InvoiceView>()
  const [scan, setScan] = useState('')
  const [scanMiss, setScanMiss] = useState<string>()
  const [q, setQ] = useState('')
  const products = useProducts({ q, active: true }, 0)

  const draft = useMemo(() => toRequest(cart), [cart])
  const quoted = useDebounced(draft, 300)
  const quote = useQuote(locationId, quoted.request)
  const completeSale = useCompleteSale(locationId ?? 0)
  const view = quote.data
  const issues = problemsByRow(view?.problems, quoted.rowKeys)
  const short = shortagesByRow(view?.shortages, quoted.rowKeys)
  const canPay = locationId != null && draft.rowKeys.length > 0 && view != null && quoted === draft
    && !quote.isFetching && (view.problems?.length ?? 0) === 0

function newSale() {
    setCart(newCart()); setTokens({}); setReceipt(undefined); setError(undefined); setPending(undefined); setPaying(false)
    }

    useEffect(() => {
    const onKey = (e: KeyboardEvent) => {
        if (e.key === 'F2') {        // same as newSale(); inlined so the effect only depends on canPay (setters are stable)
        e.preventDefault()
        setCart(newCart()); setTokens({}); setReceipt(undefined); setError(undefined); setPending(undefined); setPaying(false)
        }
        if (e.key === 'F9' && canPay) { e.preventDefault(); setPaying(true) }
    }
    window.addEventListener('keydown', onKey)
    return () => window.removeEventListener('keydown', onKey)
    }, [canPay])

  function add(productId: number, name: string, packUnitId?: number) {
    setReceipt(undefined)
    setCart((c) => addProduct(c, productId, name, packUnitId))
  }

  async function onScan() {
    const code = scan.trim()
    if (!code) return
    setScan('')
    setScanMiss(undefined)
    try {
      const m = await lookupBarcode(code)
      if (m?.productId != null && m.saleable !== false) add(m.productId, `${m.productCode ?? ''} ${m.productName ?? ''}`.trim(), m.packId)
      else setScanMiss(code)
    } catch {
      setScanMiss(code)
    }
  }

  async function complete(tenders: TenderRequest[], withTokens: Tokens = tokens) {
    if (locationId == null) return
    setError(undefined)
    setPending(tenders)
    try {
      setReceipt(await completeSale.mutateAsync(toRequest(cart, tenders, withTokens).request))
      setCart(newCart()); setTokens({}); setPending(undefined); setPaying(false)
    } catch (e) {
      const d = detailOf(e)
      if (d?.code === 'OVERRIDE_REQUIRED' && isOverride(d.action)) setOverrideAction(d.action)
      else setError(e)        // same cart, same clientRef: pressing Complete again is safe (S2)
    }
  }

  function approved(token: string) {
    const next = overrideAction === 'DISCOUNT_ABOVE_LIMIT' ? { ...tokens, discount: token } : { ...tokens, belowCost: token }
    setTokens(next)
    setOverrideAction(undefined)
    if (pending) void complete(pending, next)
  }

  const set = (patch: Partial<Cart>) => setCart((c) => ({ ...c, ...patch }))
  const small = { fontSize: 12 }

  const columns = [
    { title: t('sales.pos.columns.product'), key: 'product', render: (_: unknown, row: CartLine) => {
      const n = quoted.rowKeys.indexOf(row.key) + 1
      const parts = n > 0 ? (view?.lines ?? []).filter((l) => l.cartLine === n) : []
      return (
        <div>
          <div>{row.label} {parts.some((p) => p.prescriptionRequired) && <Tag color="purple">Rx</Tag>}</div>
          {parts.length > 0 && (
            <Typography.Text type="secondary" style={small}>
              {parts.map((p) => `${p.batchNo} (${p.expiryDate ?? '—'}) × ${p.qty} ${p.packName}`).join(' · ')}
            </Typography.Text>)}
          {(issues.rows[row.key] ?? []).map((c) => (
            <div key={c}><Typography.Text type="danger" style={small}>{label(c)}</Typography.Text></div>))}
          {short[row.key] != null && (
            <div><Typography.Text type="danger" style={small}>{t('sales.pos.onlyAvailable', { available: short[row.key] })}</Typography.Text></div>)}
        </div>)
    } },
    { title: t('sales.pos.columns.pack'), key: 'pack', width: 160, render: (_: unknown, row: CartLine) => (
      <SalePackSelect productId={row.productId} value={row.packUnitId}
        onChange={(id) => setCart((c) => updateLine(c, row.key, { packUnitId: id }))} />) },
    { title: t('sales.pos.columns.qty'), key: 'qty', width: 110, render: (_: unknown, row: CartLine) => (
      <InputNumber aria-label={t('sales.pos.columns.qty')} min={0.001} value={row.qty} style={{ width: 90 }}
        onChange={(v) => setCart((c) => updateLine(c, row.key, { qty: v ?? 0 }))} />) },
    { title: t('sales.pos.columns.discount'), key: 'discount', width: 100, render: (_: unknown, row: CartLine) => (
      <InputNumber aria-label={t('sales.pos.columns.discount')} min={0} max={100} value={row.discountPercent} style={{ width: 80 }}
        onChange={(v) => setCart((c) => updateLine(c, row.key, { discountPercent: v ?? undefined }))} />) },
    { title: t('sales.pos.columns.amount'), key: 'amount', width: 110, align: 'right' as const,
      render: (_: unknown, row: CartLine) => {
        const n = quoted.rowKeys.indexOf(row.key) + 1
        const lines = n > 0 ? (view?.lines ?? []).filter((l) => l.cartLine === n) : []
        return lines.length ? money(lines.reduce((s, l) => s + (l.netAmount ?? 0), 0)) : '—'
      } },
    { key: 'remove', width: 50, render: (_: unknown, row: CartLine) => (
      <Button type="text" danger aria-label={t('sales.pos.remove')} onClick={() => setCart((c) => removeLine(c, row.key))}>✕</Button>) },
  ]

  const totals = view?.totals
  const rows: [string, number | undefined][] = [
    [t('sales.pos.totals.gross'), totals?.gross], [t('sales.pos.totals.discount'), totals?.discount],
    [t('sales.pos.totals.taxable'), totals?.taxable], [t('sales.pos.totals.exempt'), totals?.exempt],
    [t('sales.pos.totals.vat'), totals?.vat],
  ]

  return (
    <div>
      <Space style={{ marginBottom: 16, justifyContent: 'space-between', width: '100%' }}>
        <Typography.Title level={3} style={{ margin: 0 }}>{t('sales.pos.title')}</Typography.Title>
        <Space>
          <Select<number> aria-label={t('sales.pos.location')} style={{ width: 260 }} value={locationId}
            loading={locations.isLoading} onChange={(id) => { setChosen(id); newSale() }}
            options={sellAt.map((l) => ({ value: l.id ?? 0, label: `${l.name} · ${l.branchName}` }))} />
          <Button onClick={newSale}>{t('sales.pos.newSale')}</Button>
        </Space>
      </Space>

      {!locations.isLoading && sellAt.length === 0 && <Alert type="info" showIcon message={t('sales.pos.noLocation')} />}

      {receipt && (
        <Result status="success" title={t('sales.pos.sold', { docNo: receipt.docNo })}
          subTitle={t('sales.pos.soldDetail', { total: money(receipt.totals?.total), change: money(receipt.change) })}
          extra={[
            <PrintButton key="print" primary locationId={receipt.locationId ?? 0} invoiceId={receipt.id ?? 0} />,
            <Button key="new" onClick={newSale}>{t('sales.pos.newSale')}</Button>,
          ]} />)}

      <Row gutter={16}>
        <Col xs={24} lg={16}>
          <Card>
            <Space style={{ marginBottom: 12 }} wrap>
              <Input aria-label={t('sales.pos.scan')} placeholder={t('sales.pos.scan')} style={{ width: 260 }} autoFocus
                value={scan} onChange={(e) => setScan(e.target.value)} onPressEnter={onScan} disabled={locationId == null} />
              <Select<number> aria-label={t('sales.pos.search')} placeholder={t('sales.pos.search')} style={{ width: 320 }}
                showSearch filterOption={false} onSearch={setQ} value={null as unknown as number} disabled={locationId == null}
                options={(products.data?.items ?? []).map((p) => ({ value: p.id ?? 0, label: `${p.code ?? ''} ${p.name ?? ''}` }))}
                onChange={(id, opt) => { add(id, (opt as { label: string }).label); setQ('') }} />
            </Space>
            {scanMiss && <Alert type="warning" showIcon closable style={{ marginBottom: 12 }}
              message={t('sales.pos.notFound', { code: scanMiss })} onClose={() => setScanMiss(undefined)} />}
            {issues.sale.length > 0 && <Alert type="warning" showIcon style={{ marginBottom: 12 }}
              message={issues.sale.map(label).join(' · ')} />}
            <Table<CartLine> rowKey="key" size="small" pagination={false} dataSource={cart.lines} columns={columns}
              locale={{ emptyText: <Empty description={t('sales.pos.empty')} /> }} />
          </Card>
        </Col>

        <Col xs={24} lg={8}>
          <Card>
            <Input placeholder={t('sales.pos.customerName')} aria-label={t('sales.pos.customerName')} maxLength={150}
              value={cart.customerName} onChange={(e) => set({ customerName: e.target.value })} style={{ marginBottom: 8 }} />
            <Input placeholder={t('sales.pos.customerPan')} aria-label={t('sales.pos.customerPan')} maxLength={11}
              value={cart.customerPan} onChange={(e) => set({ customerPan: e.target.value })} style={{ marginBottom: 8 }} />
            {view?.prescriberRequired && (
              <>
                <Alert type="info" showIcon style={{ marginBottom: 8 }} message={t('sales.pos.prescriptionNeeded')} />
                <Input placeholder={t('sales.pos.prescriberName')} aria-label={t('sales.pos.prescriberName')} maxLength={150}
                  value={cart.prescriberName} onChange={(e) => set({ prescriberName: e.target.value })} style={{ marginBottom: 8 }} />
                <Input placeholder={t('sales.pos.prescriberNmcNo')} aria-label={t('sales.pos.prescriberNmcNo')} maxLength={20}
                  value={cart.prescriberNmcNo} onChange={(e) => set({ prescriberNmcNo: e.target.value })} style={{ marginBottom: 8 }} />
                <Input placeholder={t('sales.pos.patientName')} aria-label={t('sales.pos.patientName')} maxLength={150}
                  value={cart.patientName} onChange={(e) => set({ patientName: e.target.value })} style={{ marginBottom: 8 }} />
              </>)}
            <Space>
              <span>{t('sales.pos.invoiceDiscount')}</span>
              <InputNumber aria-label={t('sales.pos.invoiceDiscount')} min={0} max={100} value={cart.invoiceDiscountPercent}
                onChange={(v) => set({ invoiceDiscountPercent: v ?? undefined })} />
            </Space>
            <Divider />
            {rows.map(([name, value]) => (
              <Row key={name} justify="space-between"><span>{name}</span><span>{money(value)}</span></Row>))}
            <Row justify="space-between" style={{ marginTop: 8 }}>
              <Typography.Title level={3} style={{ margin: 0 }}>{t('sales.pos.totals.total')}</Typography.Title>
              <Typography.Title level={3} style={{ margin: 0 }}>{money(totals?.total)}</Typography.Title>
            </Row>
            {quote.isFetching && <Typography.Text type="secondary">{t('sales.pos.quoting')}</Typography.Text>}
            {(view?.discountOverrideRequired || view?.belowCostOverrideRequired) && (
              <Tag color="orange" style={{ marginTop: 8 }}>{t('sales.pos.approvalNeeded')}</Tag>)}
            <Button type="primary" size="large" block style={{ marginTop: 16 }} disabled={!canPay}
              onClick={() => setPaying(true)}>{t('sales.pos.pay')}</Button>
          </Card>
        </Col>
      </Row>

      {paying && view?.totals?.total != null && (
        <PaymentModal total={view.totals.total} busy={completeSale.isPending} error={error}
          onCancel={() => { setPaying(false); setError(undefined) }} onConfirm={(tenders) => void complete(tenders)} />)}
      {overrideAction && locationId != null && (
        <OverrideModal action={overrideAction} clientRef={cart.clientRef} locationId={locationId}
          onCancel={() => setOverrideAction(undefined)} onApproved={approved} />)}
    </div>
  )
}