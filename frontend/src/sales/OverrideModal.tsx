import { Alert, Form, Input, Modal } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import { requestOverride, type OverrideAction } from './salesApi'

interface Values { username: string; password: string; reason: string }

/** The supervisor types their own credentials here; the token comes back for this cart only. */
export function OverrideModal({ action, clientRef, locationId, onCancel, onApproved }: {
  action: OverrideAction; clientRef: string; locationId: number; onCancel: () => void; onApproved: (token: string) => void
}) {
  const { t } = useTranslation()
  const [form] = Form.useForm<Values>()
  const [busy, setBusy] = useState(false)
  const [error, setError] = useState<unknown>()

  async function submit() {
    const v = await form.validateFields()
    setBusy(true)
    setError(undefined)
    try {
      onApproved(await requestOverride({ action, clientRef, locationId, reason: v.reason,
        supervisorUsername: v.username, supervisorPassword: v.password }))
    } catch (e) {
      setError(e)
      form.setFieldValue('password', '')
    } finally {
      setBusy(false)
    }
  }

  return (
    <Modal open title={t('sales.override.title')} okText={t('sales.override.approve')} onOk={submit}
      confirmLoading={busy} onCancel={onCancel} maskClosable={false} destroyOnHidden>
      <Alert type="warning" showIcon style={{ marginBottom: 16 }} message={t(`sales.override.${action}`)} />
      {error != null && <Alert type="error" showIcon style={{ marginBottom: 16 }} message={t(errorMessageKey(error))} />}
      <Form form={form} layout="vertical" autoComplete="off">
        <Form.Item name="username" label={t('sales.override.username')} rules={[{ required: true }]}>
          <Input autoFocus autoComplete="off" />
        </Form.Item>
        <Form.Item name="password" label={t('sales.override.password')} rules={[{ required: true }]}>
          <Input.Password autoComplete="new-password" />
        </Form.Item>
        <Form.Item name="reason" label={t('sales.override.reason')} rules={[{ required: true, max: 200 }]}>
          <Input />
        </Form.Item>
      </Form>
    </Modal>
  )
}