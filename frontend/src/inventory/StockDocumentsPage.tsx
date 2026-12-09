import { Alert, Button, Card, Empty, Segmented, Select, Space, Spin, Table, Tag, type TableColumnsType } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useNavigate } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { can, Permission } from '../auth/permissions'
import { useMe } from '../auth/useAuth'
import { useCurrentLocation } from './currentLocation'
import { DocumentStatusTag } from './DocumentStatusTag'
import { formatDateTime } from './format'
import { type DocumentType, type StockDocumentSummary, PAGE_SIZE, useInventoryLocations, useStockDocuments } from './inventoryApi'
import { LocationPicker } from './LocationPicker'

type View = 'all' | 'awaiting' | 'drafts'

export function StockDocumentsPage() {
  const { t } = useTranslation()
  const { data: me } = useMe()
  const locations = useInventoryLocations()
  const [locationId, setLocationId] = useCurrentLocation(locations.data)
  const [view, setView] = useState<View>('all')
  const [type, setType] = useState<DocumentType>()
  const [page, setPage] = useState(0)
  const status = view === 'awaiting' ? 'SUBMITTED' : view === 'drafts' ? 'DRAFT' : undefined
  const docs = useStockDocuments(locationId, { type, status }, page)

  const navigate = useNavigate()
  const canAdjust = me ? can(me, Permission.INVENTORY_ADJUST) : false

  if (locations.isLoading) return <Spin />
  if (locations.error) return <Alert type="error" showIcon message={t(errorMessageKey(locations.error))} />
  if (!locations.data?.length || locationId == null) return <Empty description={t('inventory.noLocations')} />

  const mine = (d: StockDocumentSummary) =>
    d.submittedBy != null && d.submittedBy.toLowerCase() === me?.username?.toLowerCase()

  const columns: TableColumnsType<StockDocumentSummary> = [
    { title: t('inventory.documents.fields.docNo'), key: 'docNo', render: (_: unknown, d) => (
        <Link to={`/stock/${locationId}/documents/${d.id}`}>{d.docNo ?? t('inventory.documents.draftNo', { id: d.id })}</Link>) },
    { title: t('inventory.documents.fields.type'), key: 'type', render: (_: unknown, d) => (d.type ? t(`inventory.documents.type.${d.type}`) : '') },
    { title: t('inventory.documents.fields.status'), key: 'status', render: (_: unknown, d) => (
        <Space size={4}><DocumentStatusTag status={d.status} />
          {d.status === 'SUBMITTED' && mine(d) ? <Tag>{t('inventory.documents.yours')}</Tag> : null}</Space>) },
    { title: t('inventory.documents.fields.createdBy'), dataIndex: 'createdBy' },
    { title: t('inventory.documents.fields.createdAt'), key: 'createdAt', render: (_: unknown, d) => formatDateTime(d.createdAt) },
    { title: t('inventory.documents.fields.submittedBy'), dataIndex: 'submittedBy' },
    { title: t('inventory.documents.fields.decidedBy'), dataIndex: 'decidedBy' },
  ]

  return (
    <Card title={t('inventory.documents.title')}
      extra={<LocationPicker locations={locations.data} value={locationId} onChange={(id) => { setLocationId(id); setPage(0) }} />}>
      <Space style={{ marginBottom: 16 }} wrap>
        <Segmented<View> value={view} onChange={(v) => { setView(v); setPage(0) }} options={[
          { value: 'all', label: t('inventory.documents.all') },
          { value: 'awaiting', label: t('inventory.documents.awaiting') },
          { value: 'drafts', label: t('inventory.documents.drafts') },
        ]} />
        <Select<DocumentType> allowClear style={{ width: 180 }} placeholder={t('inventory.documents.fields.type')}
          value={type} onChange={(v) => { setType(v); setPage(0) }} options={[
            { value: 'OPENING', label: t('inventory.documents.type.OPENING') },
            { value: 'ADJUSTMENT', label: t('inventory.documents.type.ADJUSTMENT') },
          ]} />
        {canAdjust ? (
          <>
            <Button onClick={() => navigate(`/stock/${locationId}/documents/new?type=OPENING`)}>{t('inventory.documents.new.OPENING')}</Button>
            <Button type="primary" onClick={() => navigate(`/stock/${locationId}/documents/new?type=ADJUSTMENT`)}>{t('inventory.documents.new.ADJUSTMENT')}</Button>
          </>
        ) : null}
      </Space>
      {docs.error ? <Alert type="error" showIcon style={{ marginBottom: 16 }} message={t(errorMessageKey(docs.error))} /> : null}
      <Table rowKey="id" columns={columns} dataSource={docs.data?.items ?? []} loading={docs.isFetching}
        pagination={{ current: page + 1, pageSize: PAGE_SIZE, total: docs.data?.total ?? 0, showSizeChanger: false,
          onChange: (p) => setPage(p - 1) }} />
    </Card>
  )
}