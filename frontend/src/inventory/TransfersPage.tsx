import { Button, Select, Space, Table, Tabs, Typography } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router'
import { useInventoryLocations } from './inventoryApi'
import { PAGE_SIZE, useTransfers, type Direction, type TransferStatus, type TransferSummary } from './transferApi'
import { TransferStatusTag } from './TransferStatusTag'

const STATUSES: TransferStatus[] = ['DRAFT', 'POSTED', 'DISPATCHED', 'RECEIVED', 'CANCELLED']

export function TransfersPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const locations = useInventoryLocations()
  const [chosen, setChosen] = useState<number>()
  const loc = chosen ?? locations.data?.[0]?.id
  const [direction, setDirection] = useState<Direction>('OUT')
  const [status, setStatus] = useState<TransferStatus>()
  const [page, setPage] = useState(0)
  const list = useTransfers(loc, direction, status, page)

  return (
    <div>
      <Space style={{ marginBottom: 16, justifyContent: 'space-between', width: '100%' }}>
        <Typography.Title level={3} style={{ margin: 0 }}>{t('transfers.title')}</Typography.Title>
        <Button type="primary" disabled={loc == null} onClick={() => navigate(`/transfers/${loc}/new`)}>{t('transfers.new')}</Button>
      </Space>
      <Space style={{ marginBottom: 12 }} wrap>
        <Select<number> aria-label={t('transfers.location')} style={{ width: 260 }} value={loc} loading={locations.isLoading}
          onChange={(id) => { setChosen(id); setPage(0) }}
          options={(locations.data ?? []).map((l) => ({ value: l.id ?? 0, label: `${l.name} · ${l.branchName}` }))} />
        <Select<TransferStatus> aria-label={t('transfers.statusFilter')} placeholder={t('transfers.allStatuses')} allowClear
          style={{ width: 180 }} value={status} onChange={(s) => { setStatus(s); setPage(0) }}
          options={STATUSES.map((s) => ({ value: s, label: t(`transfers.status.${s}`) }))} />
      </Space>
      <Tabs activeKey={direction} onChange={(k) => { setDirection(k as Direction); setPage(0) }}
        items={[{ key: 'OUT', label: t('transfers.outgoing') }, { key: 'IN', label: t('transfers.incoming') }]} />
      <Table<TransferSummary> rowKey="id" size="small" loading={list.isFetching} dataSource={list.data?.items ?? []}
        onRow={(r) => ({ onClick: () => navigate(`/transfers/${loc}/${r.id}`), style: { cursor: 'pointer' } })}
        pagination={{ current: page + 1, pageSize: PAGE_SIZE, total: list.data?.total ?? 0, showSizeChanger: false, onChange: (p) => setPage(p - 1) }}
        columns={[
          { title: t('transfers.columns.docNo'), dataIndex: 'docNo', render: (v?: string) => v ?? '—' },
          { title: t('transfers.columns.status'), dataIndex: 'status', render: (s?: TransferStatus) => <TransferStatusTag status={s} /> },
          { title: t('transfers.columns.kind'), dataIndex: 'kind', render: (k?: string) => (k ? t(`transfers.kind.${k as 'IN_BRANCH' | 'BETWEEN_BRANCHES'}`) : '') },
          { title: t('transfers.columns.from'), dataIndex: 'fromLocationName' },
          { title: t('transfers.columns.to'), dataIndex: 'toLocationName' },
          { title: t('transfers.columns.lines'), dataIndex: 'lineCount' },
          { title: t('transfers.columns.createdBy'), dataIndex: 'createdBy' },
        ]} />
    </div>
  )
}