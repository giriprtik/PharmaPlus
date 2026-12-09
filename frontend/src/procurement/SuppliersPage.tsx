import { Alert, Button, Card, Input, Segmented, Space, Table, Typography, type TableColumnsType } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import { can, Permission } from '../auth/permissions'
import { useMe } from '../auth/useAuth'
import { ActiveTag } from '../catalog/ActiveTag'
import { type SupplierView, PAGE_SIZE, useSetSupplierActive, useSuppliers } from './procurementApi'
import { SupplierModal } from './SupplierModal'

type ActiveFilter = 'active' | 'inactive' | 'all'

export function SuppliersPage() {
  const { t } = useTranslation()
  const { data: me } = useMe()
  const canManage = me ? can(me, Permission.PROCUREMENT_SUPPLIER_MANAGE) : false
  const [q, setQ] = useState('')
  const [filter, setFilter] = useState<ActiveFilter>('active')
  const [page, setPage] = useState(0)
  const active = filter === 'all' ? undefined : filter === 'active'
  const suppliers = useSuppliers(q, active, page)
  const setActive = useSetSupplierActive()
  const [editing, setEditing] = useState<SupplierView | 'new'>()

  const columns: TableColumnsType<SupplierView> = [
    { title: t('suppliers.fields.code'), dataIndex: 'code', width: 150 },
    { title: t('suppliers.fields.name'), key: 'name', render: (_: unknown, s) => (
        <>{s.name}{s.contactPerson ? <Typography.Text type="secondary"> · {s.contactPerson}</Typography.Text> : null}</>) },
    { title: t('suppliers.fields.panVatNo'), dataIndex: 'panVatNo', width: 130 },
    { title: t('suppliers.fields.phone'), dataIndex: 'phone', width: 140 },
    { title: t('suppliers.fields.status'), key: 'active', width: 110, render: (_: unknown, s) => <ActiveTag active={!!s.active} /> },
    ...(canManage ? [{
      key: 'actions', width: 200, render: (_: unknown, s: SupplierView) => (
        <Space>
          <Button size="small" onClick={() => setEditing(s)}>{t('suppliers.edit')}</Button>
          <Button size="small" loading={setActive.isPending} onClick={() => setActive.mutate({ id: s.id ?? 0, active: !s.active })}>
            {t(s.active ? 'suppliers.deactivate' : 'suppliers.activate')}</Button>
        </Space>) }] : []),
  ]

  return (
    <Card title={t('suppliers.title')}
      extra={canManage ? <Button type="primary" onClick={() => setEditing('new')}>{t('suppliers.new')}</Button> : null}>
      <Space style={{ marginBottom: 16 }} wrap>
        <Input.Search allowClear placeholder={t('suppliers.search')} style={{ width: 320 }}
          onSearch={(v) => { setQ(v.trim()); setPage(0) }} />
        <Segmented<ActiveFilter> value={filter} onChange={(v) => { setFilter(v); setPage(0) }} options={[
          { value: 'active', label: t('suppliers.activeOnly') },
          { value: 'inactive', label: t('suppliers.inactiveOnly') },
          { value: 'all', label: t('suppliers.all') },
        ]} />
      </Space>
      {suppliers.error ? <Alert type="error" showIcon style={{ marginBottom: 16 }} message={t(errorMessageKey(suppliers.error))} /> : null}
      {setActive.error ? <Alert type="error" showIcon style={{ marginBottom: 16 }} message={t(errorMessageKey(setActive.error))} /> : null}
      <Table rowKey="id" columns={columns} dataSource={suppliers.data?.items ?? []} loading={suppliers.isFetching}
        locale={{ emptyText: t('suppliers.empty') }}
        pagination={{ current: page + 1, pageSize: PAGE_SIZE, total: suppliers.data?.total ?? 0, showSizeChanger: false,
          onChange: (p) => setPage(p - 1) }} />
      {editing ? <SupplierModal supplier={editing === 'new' ? undefined : editing} onClose={() => setEditing(undefined)} /> : null}
    </Card>
  )
}