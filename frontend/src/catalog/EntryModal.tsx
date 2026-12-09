import { Alert, Form, Input, Modal } from 'antd'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'

export type EntryValues = { code?: string; name?: string; country?: string }
export type EntryField = { name: keyof EntryValues; label: string; max: number; required: boolean; createOnly?: boolean; help?: string }

/** Create/edit dialog for simple masters. Code is shown only when creating (it never changes). */
export function EntryModal({ title, fields, initial, isEdit, saving, error, onSave, onClose }: {
  title: string; fields: EntryField[]; initial?: EntryValues; isEdit: boolean
  saving: boolean; error: unknown; onSave: (values: EntryValues) => void; onClose: () => void
}) {
  const { t } = useTranslation()
  const [form] = Form.useForm<EntryValues>()
  return (
    <Modal open title={title} okText={t('catalog.save')} confirmLoading={saving}
           onOk={() => form.submit()} onCancel={onClose} destroyOnHidden>
      {error ? <Alert type="error" showIcon title={t(errorMessageKey(error))} style={{ marginBottom: 16 }} /> : null}
      <Form form={form} layout="vertical" initialValues={initial} onFinish={onSave}>
        {fields.filter((f) => !(isEdit && f.createOnly)).map((f) => (
          <Form.Item key={f.name} name={f.name} label={f.label} extra={f.help}
                     rules={[{ required: f.required, whitespace: true, message: t('catalog.required') }]}>
            <Input maxLength={f.max} />
          </Form.Item>
        ))}
      </Form>
    </Modal>
  )
}