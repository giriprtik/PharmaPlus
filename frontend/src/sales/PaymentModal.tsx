import { Button, Input, InputNumber, Modal, Select, Space, Typography } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { money, type TenderMethod, type TenderRequest } from './salesApi'
import { SalesProblem } from './SalesProblem'

interface Tender { method: TenderMethod; amount?: number; reference?: string }
const METHODS: TenderMethod[] = ['CASH', 'CARD', 'QR']

/** Mounted only while open, so every payment starts fresh at "cash = total". Change is display only. */
export function PaymentModal({ total, busy, error, onCancel, onConfirm }: {
  total: number; busy: boolean; error: unknown; onCancel: () => void; onConfirm: (t: TenderRequest[]) => void
}) {
  const { t } = useTranslation()
  const [tenders, setTenders] = useState<Tender[]>([{ method: 'CASH', amount: total }])
  const paid = tenders.reduce((s, x) => s + (x.amount ?? 0), 0)
  const hasCash = tenders.some((x) => x.method === 'CASH' && (x.amount ?? 0) > 0)
  const change = hasCash ? Math.max(0, paid - total) : 0
  const set = (i: number, patch: Partial<Tender>) => setTenders((ts) => ts.map((x, j) => (j === i ? { ...x, ...patch } : x)))

  return (
    <Modal open title={t('sales.payment.title')} onCancel={onCancel} maskClosable={false} footer={
      <Button type="primary" loading={busy} disabled={paid < total}
        onClick={() => onConfirm(tenders.filter((x) => (x.amount ?? 0) > 0)
          .map((x) => ({ method: x.method, amount: x.amount, reference: x.reference?.trim() || undefined })))}>
        {t('sales.payment.complete')}
      </Button>}>
      <SalesProblem error={error} />
      <Typography.Title level={3}>{t('sales.pos.totals.total')}: {money(total)}</Typography.Title>
      {tenders.map((x, i) => (
        <Space key={i} style={{ display: 'flex', marginBottom: 8 }}>
          <Select<TenderMethod> aria-label={t('sales.payment.method')} style={{ width: 110 }} value={x.method}
            onChange={(method) => set(i, { method })}
            options={METHODS.map((m) => ({ value: m, label: t(`sales.payment.methods.${m}`) }))} />
          <InputNumber aria-label={t('sales.payment.amount')} min={0} precision={2} value={x.amount}
            onChange={(v) => set(i, { amount: v ?? undefined })} autoFocus={i === 0} />
          {x.method !== 'CASH' && (
            <Input aria-label={t('sales.payment.reference')} placeholder={t('sales.payment.reference')} maxLength={100}
              value={x.reference} onChange={(e) => set(i, { reference: e.target.value })} />)}
        </Space>
      ))}
      <Button type="link" onClick={() => setTenders((ts) => [...ts, { method: 'CARD' }])}>{t('sales.payment.add')}</Button>
      <div>{t('sales.payment.paid')}: {money(paid)}</div>
      {paid < total
        ? <Typography.Text type="danger">{t('sales.payment.due')}: {money(total - paid)}</Typography.Text>
        : <Typography.Text strong>{t('sales.payment.change')}: {money(change)}</Typography.Text>}
    </Modal>
  )
}