import { Alert, Button, Card, Descriptions, InputNumber, Popconfirm, Space, Spin, Table, Tag, Typography } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate, useParams } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { TransferProblem } from './TransferProblem'
import { TransferStatusTag } from './TransferStatusTag'
import { useReceiveTransfer, useTransfer, useTransferAction, type TransferAction, type TransferLineView } from './transferApi'

/** What you can do depends on where you are: the source drafts and sends, the destination receives. */
export function TransferPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const { locationId = '0', id = '0' } = useParams()
  const loc = Number(locationId)
  const doc = useTransfer(loc, Number(id))
  const act = useTransferAction(loc)
  const receive = useReceiveTransfer(loc)
  const [arrived, setArrived] = useState<Record<number, number | undefined>>({})
  const [error, setError] = useState<unknown>()

  if (doc.isLoading) return <Spin />
  if (doc.error || !doc.data) return <Alert type="error" showIcon message={t(errorMessageKey(doc.error))} />
  const d = doc.data
  const atSource = d.fromLocationId === loc
  const atDestination = d.toLocationId === loc
  const draft = d.status === 'DRAFT'
  const receiving = atDestination && d.status === 'DISPATCHED'

  async function run(action: TransferAction) {
    setError(undefined)
    try { await act.mutateAsync({ id: d.id ?? 0, action, version: d.version ?? 0 }) } catch (e) { setError(e) }
  }

  async function onReceive() {
    setError(undefined)
    try {
      await receive.mutateAsync({ id: d.id ?? 0, body: { version: d.version ?? 0,
        lines: (d.lines ?? []).map((l) => ({ lineId: l.id, receivedQty: arrived[l.id ?? 0] ?? l.qty })) } })
    } catch (e) {
      setError(e)
    }
  }

  return (
    <div>
      <Space style={{ marginBottom: 16, justifyContent: 'space-between', width: '100%' }}>
        <Typography.Title level={3} style={{ margin: 0 }}>
          {t('transfers.docTitle', { docNo: d.docNo ?? t('transfers.status.DRAFT') })} <TransferStatusTag status={d.status} />
        </Typography.Title>
        <Space>
          {atSource && draft && <Button onClick={() => navigate(`/transfers/${loc}/${d.id}/edit`)}>{t('transfers.edit')}</Button>}
          {atSource && draft && (
            <Popconfirm title={t('transfers.cancelConfirm')} onConfirm={() => run('cancel')}><Button danger>{t('transfers.cancel')}</Button></Popconfirm>)}
          {atSource && draft && d.kind === 'IN_BRANCH' && <Button type="primary" loading={act.isPending} onClick={() => run('post')}>{t('transfers.post')}</Button>}
          {atSource && draft && d.kind === 'BETWEEN_BRANCHES' && <Button type="primary" loading={act.isPending} onClick={() => run('dispatch')}>{t('transfers.dispatch')}</Button>}
          {receiving && <Button type="primary" loading={receive.isPending} onClick={onReceive}>{t('transfers.receive')}</Button>}
        </Space>
      </Space>
      {receiving && <Alert type="info" showIcon style={{ marginBottom: 12 }} message={t('transfers.receiveHint', { user: d.dispatchedBy })} />}
      <TransferProblem error={error} />
      <Card style={{ marginBottom: 16 }}>
        <Descriptions size="small" column={{ xs: 1, md: 2 }}>
          <Descriptions.Item label={t('transfers.columns.from')}>{d.fromLocationName}</Descriptions.Item>
          <Descriptions.Item label={t('transfers.columns.to')}>{d.toLocationName}</Descriptions.Item>
          <Descriptions.Item label={t('transfers.columns.kind')}>{t(`transfers.kind.${d.kind ?? 'IN_BRANCH'}`)}</Descriptions.Item>
          <Descriptions.Item label={t('transfers.columns.createdBy')}>{d.createdBy}</Descriptions.Item>
          {d.dispatchedBy && <Descriptions.Item label={t('transfers.dispatchedBy')}>{d.dispatchedBy}</Descriptions.Item>}
          {d.receivedBy && <Descriptions.Item label={t('transfers.receivedBy')}>{d.receivedBy}</Descriptions.Item>}
          {d.note && <Descriptions.Item label={t('transfers.note')}>{d.note}</Descriptions.Item>}
        </Descriptions>
      </Card>
      <Table<TransferLineView> rowKey="id" size="small" pagination={false} dataSource={d.lines ?? []}
        columns={[
          { title: t('transfers.columns.product'), render: (_: unknown, l) => `${l.productName} · ${l.batchNo} · ${l.expiryDate ?? '—'}` },
          { title: t('transfers.columns.sent'), dataIndex: 'qty' },
          { title: t('transfers.columns.received'), width: 150, render: (_: unknown, l) => receiving
              ? <InputNumber aria-label={t('transfers.columns.received')} min={0} value={arrived[l.id ?? 0] ?? l.qty}
                  onChange={(v) => setArrived({ ...arrived, [l.id ?? 0]: v ?? 0 })} />
              : (l.receivedQty ?? '—') },
          { title: t('transfers.columns.discrepancy'), render: (_: unknown, l) => l.discrepancyKind
              ? <Tag color={l.discrepancyKind === 'SHORT' ? 'orange' : 'purple'}>
                  {t(`transfers.discrepancy.${l.discrepancyKind as 'SHORT' | 'EXCESS'}`, { qty: l.discrepancyQty })} · {l.discrepancyStatus}
                </Tag>
              : null },
        ]} />
    </div>
  )
}