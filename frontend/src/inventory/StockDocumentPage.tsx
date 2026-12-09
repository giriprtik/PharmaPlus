import { Alert, Button, Card, Descriptions, Input, Modal, Popconfirm, Space, Spin, Table, type TableColumnsType } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { can, Permission } from '../auth/permissions'
import { useMe } from '../auth/useAuth'
import { DocumentStatusTag } from './DocumentStatusTag'
import { ExpiryTag } from './ExpiryTag'
import { formatDateTime, formatQty } from './format'
import { type StockDocumentView, useCancelDocument, usePostDocument, useRejectDocument, useStockDocument,
  useSubmitDocument } from './inventoryApi'
import { ProblemAlert } from './ProblemAlert'

type Line = NonNullable<StockDocumentView['lines']>[number]

export function StockDocumentPage() {
  const { t } = useTranslation()
  const params = useParams()
  const locationId = Number(params.locationId)
  const documentId = Number(params.documentId)
  const { data: me } = useMe()
  const doc = useStockDocument(locationId, documentId)
  const submit = useSubmitDocument(locationId)
  const post = usePostDocument(locationId)
  const cancel = useCancelDocument(locationId)
  const reject = useRejectDocument(locationId)
  const [problem, setProblem] = useState<unknown>()
  const [rejecting, setRejecting] = useState(false)
  const [reason, setReason] = useState('')

  if (doc.isLoading) return <Spin />
  if (doc.error || !doc.data) return <Alert type="error" showIcon message={t(errorMessageKey(doc.error))} />

  const d = doc.data
  const v = { id: d.id ?? documentId, version: d.version ?? 0 }
  const canAdjust = me ? can(me, Permission.INVENTORY_ADJUST) : false
  const mine = d.submittedBy != null && d.submittedBy.toLowerCase() === me?.username?.toLowerCase()
  const busy = submit.isPending || post.isPending || cancel.isPending || reject.isPending
  const run = <V,>(m: { mutate: (vars: V, opts: { onError: (e: unknown) => void }) => void }, vars: V) => {
    setProblem(undefined)
    m.mutate(vars, { onError: setProblem })
  }

  const columns: TableColumnsType<Line> = [
    { title: t('inventory.documents.fields.line'), dataIndex: 'lineNo', width: 50 },
    { title: t('inventory.fields.product'), key: 'product', render: (_: unknown, l) => `${l.productCode ?? ''} ${l.productName ?? ''}` },
    { title: t('inventory.fields.batchNo'), dataIndex: 'batchNo' },
    { title: t('inventory.fields.expiryDate'), key: 'expiry', render: (_: unknown, l) => (l.expiryDate ? <ExpiryTag date={l.expiryDate} /> : '') },
    { title: t('inventory.documents.fields.direction'), key: 'direction', render: (_: unknown, l) => (l.direction ? t(`inventory.documents.direction.${l.direction}`) : '') },
    { title: t('inventory.documents.fields.qty'), key: 'qty', align: 'right', render: (_: unknown, l) => formatQty(l.qty) },
    { title: t('inventory.documents.fields.reason'), key: 'reason', render: (_: unknown, l) => (
        <>{l.reason ? t(`inventory.documents.reason.${l.reason}`) : ''}{l.note ? ` · ${l.note}` : ''}</>) },
  ]

  return (
    <Card title={`${d.type ? t(`inventory.documents.type.${d.type}`) : ''} ${d.docNo ?? t('inventory.documents.draftNo', { id: d.id })}`}
      extra={<Link to="/stock/documents">{t('inventory.documents.back')}</Link>}>
      <ProblemAlert error={problem} />
      <Descriptions size="small" column={2} style={{ marginBottom: 16 }} items={[
        { key: 'status', label: t('inventory.documents.fields.status'), children: <DocumentStatusTag status={d.status} /> },
        { key: 'created', label: t('inventory.documents.fields.createdBy'), children: `${d.createdBy ?? ''} · ${formatDateTime(d.createdAt)}` },
        ...(d.submittedBy ? [{ key: 'submitted', label: t('inventory.documents.fields.submittedBy'), children: `${d.submittedBy} · ${formatDateTime(d.submittedAt)}` }] : []),
        ...(d.decidedBy ? [{ key: 'decided', label: t('inventory.documents.fields.decidedBy'), children: `${d.decidedBy} · ${formatDateTime(d.decidedAt)}` }] : []),
        ...(d.rejectReason ? [{ key: 'reject', label: t('inventory.documents.fields.rejectReason'), children: d.rejectReason }] : []),
        ...(d.note ? [{ key: 'note', label: t('inventory.documents.fields.note'), children: d.note }] : []),
      ]} />
      <Table rowKey="lineNo" size="small" columns={columns} dataSource={d.lines ?? []} pagination={false} />

      {d.status === 'SUBMITTED' && mine ? <Alert type="info" showIcon style={{ marginTop: 16 }} message={t('inventory.documents.waiting')} /> : null}

      {canAdjust ? (
        <Space style={{ marginTop: 16 }} wrap>
          {d.status === 'DRAFT' ? (
            <Link to={`/stock/${locationId}/documents/${d.id}/edit`}><Button>{t('inventory.documents.editor.edit')}</Button></Link>
          ) : null}
          {d.status === 'DRAFT' && d.type === 'ADJUSTMENT' ? (
            <Button type="primary" loading={submit.isPending} disabled={busy} onClick={() => run(submit, v)}>
              {t('inventory.documents.actions.submit')}</Button>) : null}
          {d.status === 'DRAFT' && d.type === 'OPENING' ? (
            <Popconfirm title={t('inventory.documents.confirm.post')} onConfirm={() => run(post, v)}>
              <Button type="primary" loading={post.isPending} disabled={busy}>{t('inventory.documents.actions.post')}</Button>
            </Popconfirm>) : null}
          {d.status === 'SUBMITTED' && !mine ? (
            <>
              <Popconfirm title={t('inventory.documents.confirm.post')} onConfirm={() => run(post, v)}>
                <Button type="primary" loading={post.isPending} disabled={busy}>{t('inventory.documents.actions.approve')}</Button>
              </Popconfirm>
              <Button danger disabled={busy} onClick={() => { setReason(''); setRejecting(true) }}>{t('inventory.documents.actions.reject')}</Button>
            </>) : null}
          {d.status === 'DRAFT' || d.status === 'SUBMITTED' ? (
            <Popconfirm title={t('inventory.documents.confirm.cancel')} onConfirm={() => run(cancel, v)}>
              <Button loading={cancel.isPending} disabled={busy}>{t('inventory.documents.actions.cancel')}</Button>
            </Popconfirm>) : null}
        </Space>
      ) : null}

      <Modal open={rejecting} title={t('inventory.documents.rejectTitle')} okButtonProps={{ danger: true, disabled: !reason.trim() }}
        okText={t('inventory.documents.actions.reject')} onCancel={() => setRejecting(false)}
        onOk={() => { setRejecting(false); run(reject, { ...v, reason: reason.trim() }) }}>
        <Input.TextArea aria-label={t('inventory.documents.rejectReason')} placeholder={t('inventory.documents.rejectReason')}
          maxLength={500} rows={3} value={reason} onChange={(e) => setReason(e.target.value)} />
      </Modal>
    </Card>
  )
}