import { Button, Select, Space, Table, Tabs, Typography } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router'
import { useInventoryLocations } from './inventoryApi'
import { PAGE_SIZE, useRequisitions, type RequisitionDirection, type RequisitionStatus, type RequisitionSummary } from './requisitionApi'
import { RequisitionStatusTag } from './RequisitionStatusTag'

const STATUSES: RequisitionStatus[] = ['OPEN', 'PARTIAL', 'FILLED', 'CANCELLED']

export function RequisitionsPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const locations = useInventoryLocations()
  const [chosen, setChosen] = useState<number>()
  const loc = chosen ?? locations.data?.[0]?.id
  const [direction, setDirection] = useState<RequisitionDirection>('MINE')
  const [status, setStatus] = useState<RequisitionStatus>()
  const [page, setPage] = useState(0)
  const list = useRequisitions(loc, direction, status, page)

  return (
    <div>
      <Space style={{ marginBottom: 16, justifyContent: 'space-between', width: '100%' }}>
        <Typography.Title level={3} style={{ margin: 0 }}>{t('requisitions.title')}</Typography.Title>
        <Button type="primary" disabled={loc == null} onClick={() => navigate(`/requisitions/${loc}/new`)}>{t('requisitions.new')}</Button>
      </Space>
      <Space style={{ marginBottom: 12 }} wrap>
        <Select<number> aria-label={t('requisitions.location')} style={{ width: 260 }} value={loc} loading={locations.isLoading}
          onChange={(id) => { setChosen(id); setPage(0) }}
          options={(locations.data ?? []).map((l) => ({ value: l.id ?? 0, label: `${l.name} · ${l.branchName}` }))} />
        <Select<RequisitionStatus> aria-label={t('requisitions.statusFilter')} placeholder={t('requisitions.allStatuses')} allowClear
          style={{ width: 180 }} value={status} onChange={(s) => { setStatus(s); setPage(0) }}
          options={STATUSES.map((s) => ({ value: s, label: t(`requisitions.status.${s}`) }))} />
      </Space>
      <Tabs activeKey={direction} onChange={(k) => { setDirection(k as RequisitionDirection); setPage(0) }}
        items={[{ key: 'MINE', label: t('requisitions.mine') }, { key: 'TO_SUPPLY', label: t('requisitions.toSupply') }]} />
      <Table<RequisitionSummary> rowKey="id" size="small" loading={list.isFetching} dataSource={list.data?.items ?? []}
        onRow={(r) => ({ onClick: () => navigate(`/requisitions/${loc}/${r.id}`), style: { cursor: 'pointer' } })}
        pagination={{ current: page + 1, pageSize: PAGE_SIZE, total: list.data?.total ?? 0, showSizeChanger: false, onChange: (p) => setPage(p - 1) }}
        columns={[
          { title: t('requisitions.columns.docNo'), dataIndex: 'docNo' },
          { title: t('requisitions.columns.status'), dataIndex: 'status', render: (s?: RequisitionStatus) => <RequisitionStatusTag status={s} /> },
          { title: t('requisitions.columns.from'), dataIndex: 'requestingLocationName' },
          { title: t('requisitions.columns.supplier'), dataIndex: 'supplyingLocationName' },
          { title: t('requisitions.columns.lines'), dataIndex: 'lineCount' },
          { title: t('requisitions.columns.createdBy'), dataIndex: 'createdBy' },
        ]} />
    </div>
  )
}