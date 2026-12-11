import { Alert, Button, Card, Descriptions, Space, Spin, Table, Typography } from 'antd'
import { useTranslation } from 'react-i18next'
import { useNavigate, useParams } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { PrintButton } from './PrintButton'
import { money, nepalTime, useInvoice, type SaleLineView } from './salesApi'

export function InvoicePage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const { locationId = '0', invoiceId = '0' } = useParams()
  const loc = Number(locationId)
  const id = Number(invoiceId)
  const invoice = useInvoice(loc, id)
  const inv = invoice.data

  if (invoice.isLoading) return <Spin />
  if (invoice.error || !inv) return <Alert type="error" showIcon message={t(errorMessageKey(invoice.error))} />
  const tt = inv.totals
  return (
    <div>
      <Space style={{ marginBottom: 16, justifyContent: 'space-between', width: '100%' }}>
        <Typography.Title level={3} style={{ margin: 0 }}>{t('sales.invoice.title', { docNo: inv.docNo })}</Typography.Title>
        <Space>
        <Button onClick={() => navigate(`/sales/invoices/${loc}/${id}/return`)}>{t('sales.returns.open')}</Button>
          <PrintButton primary locationId={loc} invoiceId={id} />
        </Space>
      </Space>
      <Card style={{ marginBottom: 16 }}>
        <Descriptions size="small" column={{ xs: 1, md: 2 }}>
          <Descriptions.Item label={t('sales.print.date')}>{inv.invoiceDateBs} BS ({inv.invoiceDate}) {nepalTime(inv.issuedAt)}</Descriptions.Item>
          <Descriptions.Item label={t('sales.print.cashier')}>{inv.cashier}</Descriptions.Item>
          <Descriptions.Item label={t('sales.print.customer')}>{inv.customerName ?? '—'}</Descriptions.Item>
          <Descriptions.Item label={t('sales.print.customerPan')}>{inv.customerPan ?? '—'}</Descriptions.Item>
          {inv.prescriberName && <Descriptions.Item label={t('sales.print.prescriber')}>{inv.prescriberName} ({inv.prescriberNmcNo})</Descriptions.Item>}
          {inv.patientName && <Descriptions.Item label={t('sales.print.patient')}>{inv.patientName}</Descriptions.Item>}
          {inv.overridesUsed && <Descriptions.Item label={t('sales.invoice.overrides')}>{inv.overridesUsed}</Descriptions.Item>}
        </Descriptions>
      </Card>
      <Table<SaleLineView> rowKey="lineNo" size="small" pagination={false} dataSource={inv.lines ?? []}
        columns={[
          { title: t('sales.pos.columns.product'), dataIndex: 'productName' },
          { title: t('sales.invoice.batch'), render: (_: unknown, l) => `${l.batchNo} · ${l.expiryDate ?? '—'}` },
          { title: t('sales.pos.columns.qty'), render: (_: unknown, l) => `${l.qty} ${l.packName}` },
          { title: t('sales.invoice.unitPrice'), dataIndex: 'unitPrice', align: 'right', render: (v?: number) => money(v) },
          { title: t('sales.pos.columns.discount'), dataIndex: 'discountAmount', align: 'right', render: (v?: number) => money(v) },
          { title: t('sales.pos.columns.amount'), dataIndex: 'netAmount', align: 'right', render: (v?: number) => money(v) },
        ]} />
      <Card style={{ marginTop: 16, maxWidth: 420, marginLeft: 'auto' }}>
        {([['gross', tt?.gross], ['discount', tt?.discount], ['taxable', tt?.taxable], ['exempt', tt?.exempt], ['vat', tt?.vat]] as const)
          .map(([k, v]) => <div key={k} style={{ display: 'flex', justifyContent: 'space-between' }}><span>{t(`sales.pos.totals.${k}`)}</span><span>{money(v)}</span></div>)}
        <Typography.Title level={4} style={{ display: 'flex', justifyContent: 'space-between' }}>
          <span>{t('sales.pos.totals.total')}</span><span>{money(tt?.total)}</span>
        </Typography.Title>
        <Typography.Text type="secondary">{inv.amountInWords}</Typography.Text>
        {(inv.payments ?? []).map((p, i) => (
          <div key={i} style={{ display: 'flex', justifyContent: 'space-between' }}>
            <span>{t(`sales.payment.methods.${(p.method ?? 'CASH') as 'CASH' | 'CARD' | 'QR'}`)}</span><span>{money(p.amount)}</span>
          </div>))}
        <div style={{ display: 'flex', justifyContent: 'space-between' }}><span>{t('sales.payment.change')}</span><span>{money(inv.change)}</span></div>
      </Card>
    </div>
  )
}