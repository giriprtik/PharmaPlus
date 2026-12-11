import { Select, Space, Table, Typography } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router'
import { useInventoryLocations } from '../inventory/inventoryApi'
import { formatMoney } from './format'
import { PAGE_SIZE, useSupplierReturns, type SupplierReturnStatus, type SupplierReturnSummary } from './procurementApi'
import { SupplierReturnStatusTag } from './SupplierReturnStatusTag'

const STATUSES: SupplierReturnStatus[] = ['DRAFT', 'POSTED', 'CANCELLED']

/** Returns are started from a posted goods receipt ("Return to supplier"), so this page only lists them. */
export function SupplierReturnsPage() {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const locations = useInventoryLocations()
  const [chosen, setChosen] = useState<number>()
  const locationId = chosen ?? locations.data?.[0]?.id
  const [status, setStatus] = useState<SupplierReturnStatus>()
  const [page, setPage] = useState(0)
  const list = useSupplierReturns(locationId, status, page)

  return (
    <div>
      <Typography.Title level={3}>{t('supplierReturns.title')}</Typography.Title>
      <Typography.Paragraph type="secondary">{t('supplierReturns.howToStart')}</Typography.Paragraph>
      <Space style={{ marginBottom: 16 }} wrap>
        <Select<number> aria-label={t('supplierReturns.location')} style={{ width: 260 }} value={locationId}
          loading={locations.isLoading} onChange={(id) => { setChosen(id); setPage(0) }}
          options={(locations.data ?? []).map((l) => ({ value: l.id ?? 0, label: `${l.name} · ${l.branchName}` }))} />
        <Select<SupplierReturnStatus> aria-label={t('supplierReturns.statusFilter')} placeholder={t('supplierReturns.allStatuses')}
          allowClear style={{ width: 180 }} value={status} onChange={(s) => { setStatus(s); setPage(0) }}
          options={STATUSES.map((s) => ({ value: s, label: t(`supplierReturns.status.${s}`) }))} />
      </Space>
      <Table<SupplierReturnSummary> rowKey="id" size="small" loading={list.isFetching} dataSource={list.data?.items ?? []}
        onRow={(r) => ({ onClick: () => navigate(`/supplier-returns/${locationId}/${r.id}`), style: { cursor: 'pointer' } })}
        pagination={{ current: page + 1, pageSize: PAGE_SIZE, total: list.data?.total ?? 0, showSizeChanger: false,
          onChange: (p) => setPage(p - 1) }}
        columns={[
          { title: t('supplierReturns.columns.docNo'), dataIndex: 'docNo', render: (v?: string) => v ?? '—' },
          { title: t('supplierReturns.columns.status'), dataIndex: 'status', render: (s?: SupplierReturnStatus) => <SupplierReturnStatusTag status={s} /> },
          { title: t('supplierReturns.columns.supplier'), dataIndex: 'supplierName' },
          { title: t('supplierReturns.columns.receipt'), dataIndex: 'goodsReceiptDocNo' },
          { title: t('supplierReturns.columns.createdBy'), dataIndex: 'createdBy' },
          { title: t('supplierReturns.columns.total'), dataIndex: 'totalAmount', align: 'right', render: (v?: number) => (v == null ? '—' : formatMoney(v)) },
        ]} />
    </div>
  )
}