import { Alert, Button, Card, Descriptions, Popconfirm, Space, Spin, Table, Typography } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate, useParams } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { RequisitionStatusTag } from './RequisitionStatusTag'
import { useCancelRequisition, useFillRequisition, useRequisition, type RequisitionLineView } from './requisitionApi'
import { TransferProblem } from './TransferProblem'

/** The supplier fills it (opens the transfer draft it made); the requester can cancel while nothing was sent. */
export function RequisitionPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const { locationId = '0', id = '0' } = useParams()
  const loc = Number(locationId)
  const req = useRequisition(loc, Number(id))
  const fill = useFillRequisition(loc)
  const cancel = useCancelRequisition(loc)
  const [error, setError] = useState<unknown>()

  if (req.isLoading) return <Spin />
  if (req.error || !req.data) return <Alert type="error" showIcon message={t(errorMessageKey(req.error))} />
  const r = req.data
  const atSupplier = r.supplyingLocationId === loc
  const atRequester = r.requestingLocationId === loc
  const fillable = atSupplier && (r.status === 'OPEN' || r.status === 'PARTIAL')
  const nothingSent = (r.lines ?? []).every((l) => (l.carried ?? 0) <= 0)
  const cancellable = atRequester && nothingSent && r.status !== 'CANCELLED'

  async function onFill() {
    setError(undefined)
    try {
      const draft = await fill.mutateAsync({ id: r.id ?? 0, version: r.version ?? 0 })
      navigate(`/transfers/${loc}/${draft.id}`)
    } catch (e) {
      setError(e)
    }
  }

  async function onCancel() {
    setError(undefined)
    try { await cancel.mutateAsync({ id: r.id ?? 0, version: r.version ?? 0 }) } catch (e) { setError(e) }
  }

  return (
    <div>
      <Space style={{ marginBottom: 16, justifyContent: 'space-between', width: '100%' }}>
        <Typography.Title level={3} style={{ margin: 0 }}>
          {t('requisitions.docTitle', { docNo: r.docNo })} <RequisitionStatusTag status={r.status} />
        </Typography.Title>
        <Space>
          {cancellable && (
            <Popconfirm title={t('requisitions.cancelConfirm')} onConfirm={onCancel}><Button danger>{t('requisitions.cancel')}</Button></Popconfirm>)}
          {fillable && <Button type="primary" loading={fill.isPending} onClick={onFill}>{t('requisitions.fill')}</Button>}
        </Space>
      </Space>
      {fillable && <Alert type="info" showIcon style={{ marginBottom: 12 }} message={t('requisitions.fillHint')} />}
      <TransferProblem error={error} />
      <Card style={{ marginBottom: 16 }}>
        <Descriptions size="small" column={{ xs: 1, md: 2 }}>
          <Descriptions.Item label={t('requisitions.columns.from')}>{r.requestingLocationName}</Descriptions.Item>
          <Descriptions.Item label={t('requisitions.columns.supplier')}>{r.supplyingLocationName}</Descriptions.Item>
          <Descriptions.Item label={t('requisitions.columns.createdBy')}>{r.createdBy}</Descriptions.Item>
          {r.note && <Descriptions.Item label={t('requisitions.note')}>{r.note}</Descriptions.Item>}
        </Descriptions>
      </Card>
      <Table<RequisitionLineView> rowKey="id" size="small" pagination={false} dataSource={r.lines ?? []}
        columns={[
          { title: t('requisitions.columns.product'), render: (_: unknown, l) => `${l.productCode ?? ''} ${l.productName ?? ''}` },
          { title: t('requisitions.columns.asked'), render: (_: unknown, l) => `${l.qty} ${l.packName}` },
          { title: t('requisitions.columns.carried'), dataIndex: 'carried' },
          { title: t('requisitions.columns.outstanding'), dataIndex: 'outstanding' },
          ...(atSupplier ? [{ title: t('requisitions.columns.available'), dataIndex: 'availableAtSupplier' }] : []),
        ]} />
      {(r.transfers ?? []).length > 0 && (
        <Card size="small" style={{ marginTop: 16 }} title={t('requisitions.transfers')}>
          {(r.transfers ?? []).map((x) => (
            <div key={x.id}>
              <Link to={`/transfers/${loc}/${x.id}`}>{x.docNo ?? t('transfers.status.DRAFT')}</Link> · {t(`transfers.status.${x.status ?? 'DRAFT'}`)}
            </div>))}
        </Card>)}
    </div>
  )
}