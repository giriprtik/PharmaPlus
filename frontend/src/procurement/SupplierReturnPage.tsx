import { Alert, Button, Card, Descriptions, Popconfirm, Space, Spin, Table, Typography } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate, useParams } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { formatMoney } from './format'
import { ProcurementProblem } from './ProcurementProblem'
import { useSupplierReturn, useSupplierReturnAction, type SupplierReturnView } from './procurementApi'
import { SupplierReturnStatusTag } from './SupplierReturnStatusTag'

type Line = NonNullable<SupplierReturnView['lines']>[number]

export function SupplierReturnPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const { locationId = '0', returnId = '0' } = useParams()
  const loc = Number(locationId)
  const id = Number(returnId)
  const doc = useSupplierReturn(loc, id)
  const act = useSupplierReturnAction(loc)
  const [error, setError] = useState<unknown>()

  if (doc.isLoading) return <Spin />
  if (doc.error || !doc.data) return <Alert type="error" showIcon message={t(errorMessageKey(doc.error))} />
  const d = doc.data
  const draft = d.status === 'DRAFT'

  async function run(action: 'post' | 'cancel') {
    setError(undefined)
    try {
      await act.mutateAsync({ id, action, version: d.version ?? 0 })
    } catch (e) {
      setError(e)
    }
  }

  return (
    <div>
      <Space style={{ marginBottom: 16, justifyContent: 'space-between', width: '100%' }}>
        <Typography.Title level={3} style={{ margin: 0 }}>
          {t('supplierReturns.docTitle', { docNo: d.docNo ?? t('supplierReturns.status.DRAFT') })} <SupplierReturnStatusTag status={d.status} />
        </Typography.Title>
        <Space>
          {draft && <Button onClick={() => navigate(`/supplier-returns/${loc}/${id}/edit`)}>{t('supplierReturns.edit')}</Button>}
          {draft && (
            <Popconfirm title={t('supplierReturns.cancelConfirm')} onConfirm={() => run('cancel')}>
              <Button danger>{t('supplierReturns.cancel')}</Button>
            </Popconfirm>)}
          {draft && <Button type="primary" loading={act.isPending} onClick={() => run('post')}>{t('supplierReturns.post')}</Button>}
        </Space>
      </Space>
      {draft && <Alert type="info" showIcon style={{ marginBottom: 12 }} message={t('supplierReturns.fourEyes', { user: d.createdBy })} />}
      <ProcurementProblem error={error} />
      <Card style={{ marginBottom: 16 }}>
        <Descriptions size="small" column={{ xs: 1, md: 2 }}>
          <Descriptions.Item label={t('supplierReturns.columns.supplier')}>{d.supplierName}</Descriptions.Item>
          <Descriptions.Item label={t('supplierReturns.columns.receipt')}>{d.goodsReceiptDocNo}</Descriptions.Item>
          <Descriptions.Item label={t('supplierReturns.reason')}>{d.reason}</Descriptions.Item>
          <Descriptions.Item label={t('supplierReturns.columns.createdBy')}>{d.createdBy}</Descriptions.Item>
          {d.postedBy && <Descriptions.Item label={t('supplierReturns.postedBy')}>{d.postedBy} · {d.returnDate}</Descriptions.Item>}
        </Descriptions>
      </Card>
      <Table<Line> rowKey="id" size="small" pagination={false} dataSource={d.lines ?? []}
        columns={[
          { title: t('supplierReturns.columns.product'), render: (_: unknown, l) => `${l.productName} · ${l.batchNo} · ${l.expiryDate ?? '—'}` },
          { title: t('supplierReturns.columns.qty'), render: (_: unknown, l) => `${l.qty} ${l.packName}` },
          { title: t('supplierReturns.columns.from'), dataIndex: 'fromLocationName' },
          { title: t('supplierReturns.columns.amount'), dataIndex: 'amount', align: 'right', render: (v?: number) => (v == null ? '—' : formatMoney(v)) },
        ]} />
      {d.totalAmount != null && (
        <Typography.Title level={4} style={{ textAlign: 'right', marginTop: 12 }}>
          {t('supplierReturns.columns.total')}: {formatMoney(d.totalAmount)}
        </Typography.Title>)}
    </div>
  )
}