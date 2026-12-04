import { Alert, App as AntApp, Button, Checkbox, Form, Input, InputNumber, Modal, Select, Space, Table, Tag, type TableColumnsType } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import { ActiveTag } from './ActiveTag'
import { type CustomFieldType, type CustomFieldView, useCreateCustomField, useCustomFields, useSetActive, useUpdateCustomField } from './catalogApi'
import { RowActions } from './RowActions'

const TYPES: CustomFieldType[] = ['TEXT', 'NUMBER', 'BOOLEAN', 'DATE', 'SELECT']
type Values = { code?: string; name?: string; type?: CustomFieldType; options?: string[]; required?: boolean; sortOrder?: number }

export function CustomFieldsTab({ canManage }: { canManage: boolean }) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const fields = useCustomFields()
  const create = useCreateCustomField()
  const update = useUpdateCustomField()
  const setActive = useSetActive()
  const [editing, setEditing] = useState<CustomFieldView | 'new' | null>(null)

  const close = () => { create.reset(); update.reset(); setEditing(null) }
  const done = { onSuccess: () => { void message.success(t('catalog.saved')); close() } }
  const save = (v: Values) => {
    const options = v.type === 'SELECT' || (editing !== 'new' && editing?.type === 'SELECT') ? v.options ?? [] : undefined
    if (editing === 'new') {
      create.mutate({ code: v.code ?? '', name: v.name ?? '', type: v.type ?? 'TEXT', options,
        required: v.required ?? false, sortOrder: v.sortOrder ?? 0 }, done)
    } else if (editing) {
      update.mutate({ id: editing.id!, body: { name: v.name ?? '', options, required: v.required ?? false,
        sortOrder: v.sortOrder ?? 0, version: editing.version! } }, done)
    }
  }
  const toggle = (f: CustomFieldView) => setActive.mutate({ resource: 'custom-fields', id: f.id!, active: !f.active },
    { onError: (e) => void message.error(t(errorMessageKey(e))) })

  const columns: TableColumnsType<CustomFieldView> = [
    { title: t('catalog.customFields.sortOrder'), dataIndex: 'sortOrder', width: 70 },
    { title: t('catalog.fields.code'), dataIndex: 'code', width: 180 },
    { title: t('catalog.fields.name'), dataIndex: 'name' },
    { title: t('catalog.customFields.type'), key: 'type', width: 140,
      render: (_: unknown, f) => (f.type ? t(`catalog.customFields.types.${f.type}`) : '') },
    { title: t('catalog.customFields.options'), key: 'options',
      render: (_: unknown, f) => <Space size={[4, 4]} wrap>{f.options?.map((o) => <Tag key={o}>{o}</Tag>)}</Space> },
    { title: t('catalog.customFields.required'), key: 'required', width: 100,
      render: (_: unknown, f) => (f.required ? t('catalog.customFields.yes') : '') },
    { title: t('catalog.fields.status'), key: 'status', width: 110, render: (_: unknown, f) => <ActiveTag active={f.active} /> },
    ...(canManage ? [{
      title: t('catalog.fields.actions'), key: 'actions', width: 220,
      render: (_: unknown, f: CustomFieldView) => <RowActions active={f.active} onEdit={() => setEditing(f)} onToggle={() => toggle(f)} />,
    }] : []),
  ]

  return (
    <>
      {canManage && <Button type="primary" onClick={() => setEditing('new')} style={{ marginBottom: 16 }}>{t('catalog.add')}</Button>}
      {fields.isError && <Alert type="error" showIcon title={t(errorMessageKey(fields.error))} style={{ marginBottom: 16 }} />}
      <Table<CustomFieldView> rowKey="id" size="small" columns={columns} dataSource={fields.data}
             loading={fields.isPending} pagination={false} />
      {editing && (
        <CustomFieldModal editing={editing} saving={create.isPending || update.isPending}
                          error={create.error ?? update.error} onSave={save} onClose={close} />
      )}
    </>
  )
}

function CustomFieldModal({ editing, saving, error, onSave, onClose }: {
  editing: CustomFieldView | 'new'; saving: boolean; error: unknown; onSave: (v: Values) => void; onClose: () => void
}) {
  const { t } = useTranslation()
  const [form] = Form.useForm<Values>()
  const isEdit = editing !== 'new'
  const type = Form.useWatch('type', form) ?? (isEdit ? editing.type : undefined)
  const required = Form.useWatch('required', form)
  const what = t('catalog.what.customField')

  return (
    <Modal open title={isEdit ? t('catalog.editTitle', { what, code: editing.code }) : t('catalog.addTitle', { what })}
           okText={t('catalog.save')} confirmLoading={saving} onOk={() => form.submit()} onCancel={onClose} destroyOnHidden>
      {error ? <Alert type="error" showIcon title={t(errorMessageKey(error))} style={{ marginBottom: 16 }} /> : null}
      <Form form={form} layout="vertical" onFinish={onSave}
            initialValues={isEdit
              ? { name: editing.name, options: editing.options, required: editing.required, sortOrder: editing.sortOrder }
              : { type: 'TEXT', required: false, sortOrder: 0 }}>
        {!isEdit && (
          <>
            <Form.Item name="code" label={t('catalog.fields.code')} extra={t('catalog.unitCodeHelp')}
                       rules={[{ required: true, whitespace: true, message: t('catalog.required') }]}>
              <Input maxLength={40} />
            </Form.Item>
            <Form.Item name="type" label={t('catalog.customFields.type')} rules={[{ required: true }]}>
              <Select options={TYPES.map((v) => ({ value: v, label: t(`catalog.customFields.types.${v}`) }))} />
            </Form.Item>
          </>
        )}
        <Form.Item name="name" label={t('catalog.fields.name')}
                   rules={[{ required: true, whitespace: true, message: t('catalog.required') }]}>
          <Input maxLength={100} />
        </Form.Item>
        {type === 'SELECT' && (
          <Form.Item name="options" label={t('catalog.customFields.options')} extra={t('catalog.customFields.optionsHelp')}
                     rules={[{ required: true, type: 'array', min: 1, message: t('catalog.required') }]}>
            <Select mode="tags" open={false} tokenSeparators={[',']} />
          </Form.Item>
        )}
        <Form.Item name="sortOrder" label={t('catalog.customFields.sortOrder')}>
          <InputNumber min={0} max={999} precision={0} />
        </Form.Item>
        <Form.Item name="required" valuePropName="checked">
          <Checkbox>{t('catalog.customFields.required')}</Checkbox>
        </Form.Item>
        {required && !(isEdit && editing.required) && (
          <Alert type="warning" showIcon title={t('catalog.customFields.requiredWarning')} />
        )}
      </Form>
    </Modal>
  )
}