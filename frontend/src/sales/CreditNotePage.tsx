import { Alert, Button, Card, Descriptions, Space, Spin, Table, Typography } from 'antd'
import { useTranslation } from 'react-i18next'
import { useNavigate, useParams } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { PrintCreditNoteButton } from './PrintCreditNoteButton'
import { money, nepalTime, useCreditNote, type ReturnView } from './salesApi'

type Line = NonNullable<ReturnView['lines']>[number]

export function CreditNotePage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const { locationId = '0', returnId = '0' } = useParams()
  const loc = Number(locationId)
  const id = Number(returnId)
  const cn = useCreditNote(loc, id)
  if (cn.isLoading) return <Spin />
  if (cn.error || !cn.data) return <Alert type="error" showIcon message={t(errorMessageKey(cn.error))} />
  const c = cn.data
  return (
    <div>
      <Space style={{ marginBottom: 16, justifyContent: 'space-between', width: '100%' }}>
        <Typography.Title level={3} style={{ margin: 0 }}>{t('sales.creditNote.title', { docNo: c.docNo })}</Typography.Title>
        <Space>
          <Button onClick={() => navigate(`/sales/invoices/${loc}/${c.invoiceId}`)}>{t('sales.creditNote.toInvoice', { docNo: c.invoiceDocNo })}</Button>
          <PrintCreditNoteButton locationId={loc} returnId={id} />
        </Space>
      </Space>
      <Card style={{ marginBottom: 16 }}>
        <Descriptions size="small" column={{ xs: 1, md: 2 }}>
          <Descriptions.Item label={t('sales.print.date')}>{c.returnDate} {nepalTime(c.issuedAt)}</Descriptions.Item>
          <Descriptions.Item label={t('sales.print.cashier')}>{c.cashier}</Descriptions.Item>
          <Descriptions.Item label={t('sales.returns.reason')}>{c.reason}</Descriptions.Item>
          {c.overridesUsed && <Descriptions.Item label={t('sales.invoice.overrides')}>{c.overridesUsed}</Descriptions.Item>}
        </Descriptions>
      </Card>
      <Table<Line> rowKey="lineNo" size="small" pagination={false} dataSource={c.lines ?? []}
        columns={[
          { title: t('sales.pos.columns.product'), dataIndex: 'productName' },
          { title: t('sales.invoice.batch'), render: (_: unknown, l) => `${l.batchNo} · ${l.expiryDate ?? '—'}` },
          { title: t('sales.pos.columns.qty'), render: (_: unknown, l) => `${l.qty} ${l.packName}` },
          { title: t('sales.returns.destination'), render: (_: unknown, l) =>
              t(l.destination === 'QUARANTINE' ? 'sales.returns.quarantine' : 'sales.returns.restock') },
          { title: t('sales.pos.columns.amount'), dataIndex: 'netAmount', align: 'right', render: (v?: number) => money(v) },
        ]} />
      <Card style={{ marginTop: 16, maxWidth: 420, marginLeft: 'auto' }}>
        <Typography.Title level={4} style={{ display: 'flex', justifyContent: 'space-between' }}>
          <span>{t('sales.returns.refundTotal')}</span><span>{money(c.totals?.total)}</span>
        </Typography.Title>
        {(c.refunds ?? []).map((x, i) => (
          <div key={i} style={{ display: 'flex', justifyContent: 'space-between' }}>
            <span>{t(`sales.payment.methods.${(x.method ?? 'CASH') as 'CASH' | 'CARD' | 'QR'}`)}</span><span>{money(x.amount)}</span>
          </div>))}
      </Card>
    </div>
  )
}