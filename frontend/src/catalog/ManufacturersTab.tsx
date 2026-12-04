import { Alert, App as AntApp, Button, Input, Space, Table, type TableColumnsType } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import { ActiveTag } from './ActiveTag'
import { type ManufacturerView, PAGE_SIZE, useCreateManufacturer, useManufacturers, useSetActive, useUpdateManufacturer } from './catalogApi'
import { type EntryValues, EntryModal } from './EntryModal'
import { RowActions } from './RowActions'

export function ManufacturersTab({ canManage }: { canManage: boolean }) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const [q, setQ] = useState('')
  const [page, setPage] = useState(0)
  const list = useManufacturers(q, page)
  const create = useCreateManufacturer()
  const update = useUpdateManufacturer()
  const setActive = useSetActive()
  const [editing, setEditing] = useState<ManufacturerView | 'new' | null>(null)

  const close = () => { create.reset(); update.reset(); setEditing(null) }
  const done = { onSuccess: () => { void message.success(t('catalog.saved')); close() } }
  const save = (v: EntryValues) => {
    if (editing === 'new') create.mutate({ code: v.code ?? '', name: v.name ?? '', country: v.country || undefined }, done)
    else if (editing) update.mutate({ id: editing.id!, body: { name: v.name ?? '', country: v.country || undefined, version: editing.version! } }, done)
  }
  const toggle = (m: ManufacturerView) => setActive.mutate({ resource: 'manufacturers', id: m.id!, active: !m.active },
    { onError: (e) => void message.error(t(errorMessageKey(e))) })

  const columns: TableColumnsType<ManufacturerView> = [
    { title: t('catalog.fields.code'), dataIndex: 'code', width: 180 },
    { title: t('catalog.fields.name'), dataIndex: 'name' },
    { title: t('catalog.fields.country'), dataIndex: 'country', width: 160 },
    { title: t('catalog.fields.status'), key: 'status', width: 120, render: (_: unknown, m) => <ActiveTag active={m.active} /> },
    ...(canManage ? [{
      title: t('catalog.fields.actions'), key: 'actions', width: 220,
      render: (_: unknown, m: ManufacturerView) => <RowActions active={m.active} onEdit={() => setEditing(m)} onToggle={() => toggle(m)} />,
    }] : []),
  ]

  return (
    <>
      <Space style={{ marginBottom: 16 }} wrap>
        <Input.Search placeholder={t('catalog.search')} allowClear style={{ width: 300 }}
                      onSearch={(value) => { setQ(value.trim()); setPage(0) }} />
        {canManage && <Button type="primary" onClick={() => setEditing('new')}>{t('catalog.add')}</Button>}
      </Space>
      {list.isError && <Alert type="error" showIcon title={t(errorMessageKey(list.error))} style={{ marginBottom: 16 }} />}
      <Table<ManufacturerView> rowKey="id" size="small" columns={columns} dataSource={list.data?.items}
             loading={list.isFetching}
             pagination={{ current: page + 1, pageSize: PAGE_SIZE, total: list.data?.total, showSizeChanger: false,
                           onChange: (p) => setPage(p - 1) }} />
      {editing && (
        <EntryModal
          isEdit={editing !== 'new'}
          title={editing === 'new' ? t('catalog.addTitle', { what: t('catalog.what.manufacturer') })
            : t('catalog.editTitle', { what: t('catalog.what.manufacturer'), code: editing.code })}
          fields={[
            { name: 'code', label: t('catalog.fields.code'), max: 30, required: true, createOnly: true, help: t('catalog.codeHelp') },
            { name: 'name', label: t('catalog.fields.name'), max: 150, required: true },
            { name: 'country', label: t('catalog.fields.country'), max: 60, required: false },
          ]}
          initial={editing === 'new' ? {} : { name: editing.name, country: editing.country ?? undefined }}
          saving={create.isPending || update.isPending} error={create.error ?? update.error}
          onSave={save} onClose={close}
        />
      )}
    </>
  )
}