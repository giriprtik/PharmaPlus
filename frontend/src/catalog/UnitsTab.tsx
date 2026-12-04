import { Alert, App as AntApp, Button, Table, type TableColumnsType } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import { ActiveTag } from './ActiveTag'
import { type UnitView, useCreateUnit, useSetActive, useUnits, useUpdateUnit } from './catalogApi'
import { type EntryValues, EntryModal } from './EntryModal'
import { RowActions } from './RowActions'

export function UnitsTab({ canManage }: { canManage: boolean }) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const units = useUnits()
  const create = useCreateUnit()
  const update = useUpdateUnit()
  const setActive = useSetActive()
  const [editing, setEditing] = useState<UnitView | 'new' | null>(null)

  const close = () => { create.reset(); update.reset(); setEditing(null) }
  const done = { onSuccess: () => { void message.success(t('catalog.saved')); close() } }
  const save = (v: EntryValues) => {
    if (editing === 'new') create.mutate({ code: v.code ?? '', name: v.name ?? '' }, done)
    else if (editing) update.mutate({ id: editing.id!, body: { name: v.name ?? '', version: editing.version! } }, done)
  }
  const toggle = (u: UnitView) => setActive.mutate({ resource: 'units', id: u.id!, active: !u.active },
    { onError: (e) => void message.error(t(errorMessageKey(e))) })

  const columns: TableColumnsType<UnitView> = [
    { title: t('catalog.fields.code'), dataIndex: 'code', width: 180 },
    { title: t('catalog.fields.name'), dataIndex: 'name' },
    { title: t('catalog.fields.status'), key: 'status', width: 120, render: (_: unknown, u) => <ActiveTag active={u.active} /> },
    ...(canManage ? [{
      title: t('catalog.fields.actions'), key: 'actions', width: 220,
      render: (_: unknown, u: UnitView) => <RowActions active={u.active} onEdit={() => setEditing(u)} onToggle={() => toggle(u)} />,
    }] : []),
  ]

  return (
    <>
      {canManage && <Button type="primary" onClick={() => setEditing('new')} style={{ marginBottom: 16 }}>{t('catalog.add')}</Button>}
      {units.isError && <Alert type="error" showIcon title={t(errorMessageKey(units.error))} style={{ marginBottom: 16 }} />}
      <Table<UnitView> rowKey="id" size="small" columns={columns} dataSource={units.data} loading={units.isPending} pagination={false} />
      {editing && (
        <EntryModal
          isEdit={editing !== 'new'}
          title={editing === 'new' ? t('catalog.addTitle', { what: t('catalog.what.unit') })
            : t('catalog.editTitle', { what: t('catalog.what.unit'), code: editing.code })}
          fields={[
            { name: 'code', label: t('catalog.fields.code'), max: 20, required: true, createOnly: true, help: t('catalog.unitCodeHelp') },
            { name: 'name', label: t('catalog.fields.name'), max: 50, required: true },
          ]}
          initial={editing === 'new' ? {} : { name: editing.name }}
          saving={create.isPending || update.isPending} error={create.error ?? update.error}
          onSave={save} onClose={close}
        />
      )}
    </>
  )
}