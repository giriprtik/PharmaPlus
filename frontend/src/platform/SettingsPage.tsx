import { Alert, App as AntApp, Button, Form, InputNumber, Modal, Space, Table, Tag, Typography, type TableColumnsType } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import type { components } from '../api/schema'
import { PageTitle } from '../components/PageTitle'
import { type SettingId, settingId } from './settingLabels'
import { useResetSetting, useSettings, useUpdateSetting } from './settingsApi'

type SettingView = components['schemas']['SettingView']

function useSettingText() {
  const { t } = useTranslation()
  return {
    label: (s: SettingView) => { const id = settingId(s.key); return id ? t(`settings.items.${id}.label`) : s.key },
    help: (s: SettingView) => { const id = settingId(s.key); return id ? t(`settings.items.${id}.help`) : '' },
    withUnit: (s: SettingView, value?: string) => {
      const id = settingId(s.key)
      return id ? `${value} ${t(`settings.items.${id}.unit`)}` : value
    },
  }
}

export function SettingsPage() {
  const { t } = useTranslation()
  const { message, modal } = AntApp.useApp()
  const settings = useSettings()
  const reset = useResetSetting()
  const text = useSettingText()
  const [editing, setEditing] = useState<SettingView | null>(null)

  const confirmReset = (s: SettingView) => modal.confirm({
    title: t('settings.reset'),
    content: t('settings.resetConfirm', { name: text.label(s), value: text.withUnit(s, s.defaultValue) }),
    okText: t('settings.reset'), cancelText: t('settings.cancel'),
    onOk: () => reset.mutateAsync({ key: s.key as string, version: s.version ?? undefined })
      .then(() => void message.success(t('settings.resetDone')), (e) => void message.error(t(errorMessageKey(e)))),
  })

  const columns: TableColumnsType<SettingView> = [
    {
      title: t('settings.fields.setting'), key: 'setting',
      render: (_: unknown, s) => (
        <Space direction="vertical" size={0}>
          <Typography.Text strong>{text.label(s)}</Typography.Text>
          <Typography.Text type="secondary">{text.help(s)}</Typography.Text>
        </Space>
      ),
    },
    {
      title: t('settings.fields.value'), key: 'value',
      render: (_: unknown, s) => (
        <Space>
          {text.withUnit(s, s.value)}
          {s.changed ? null : <Tag>{t('settings.atDefault')}</Tag>}
        </Space>
      ),
    },
    { title: t('settings.fields.default'), key: 'default', render: (_: unknown, s) => text.withUnit(s, s.defaultValue) },
    { title: t('settings.fields.range'), key: 'range', render: (_: unknown, s) => `${s.min} – ${s.max}` },
    {
      title: t('settings.fields.changed'), key: 'changed',
      render: (_: unknown, s) => s.changed && s.updatedAt
        ? t('settings.changedBy', { user: s.updatedBy, date: new Date(s.updatedAt).toLocaleString() })
        : '',
    },
    {
      title: t('settings.fields.actions'), key: 'actions',
      render: (_: unknown, s) => (
        <Space>
          <Button size="small" onClick={() => setEditing(s)}>{t('settings.edit')}</Button>
          {s.changed && <Button size="small" onClick={() => confirmReset(s)}>{t('settings.reset')}</Button>}
        </Space>
      ),
    },
  ]

  return (
    <>
      <PageTitle title={t('settings.title')} />
      <Typography.Paragraph type="secondary">{t('settings.intro')}</Typography.Paragraph>
      {settings.isError && <Alert type="error" showIcon title={t(errorMessageKey(settings.error))} style={{ marginBottom: 16 }} />}
      <Table rowKey="key" columns={columns} dataSource={settings.data} loading={settings.isPending} pagination={false} />
      <EditSettingModal setting={editing} onClose={() => setEditing(null)} />
    </>
  )
}

function EditSettingModal({ setting, onClose }: { setting: SettingView | null; onClose: () => void }) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const update = useUpdateSetting()
  const text = useSettingText()
  const [form] = Form.useForm<{ value: number }>()
  const close = () => { update.reset(); onClose() }

  if (!setting) return null
  const decimals = setting.type === 'DECIMAL' ? 2 : 0

  const submit = ({ value }: { value: number }) => {
    if (update.isPending) return
    update.mutate(
      { key: setting.key as string, value: String(value), version: setting.version ?? undefined },
      { onSuccess: () => { void message.success(t('settings.saved')); close() } },
    )
  }

  return (
    <Modal open title={text.label(setting)} okText={t('settings.save')} cancelText={t('settings.cancel')}
           confirmLoading={update.isPending} onOk={() => form.submit()} onCancel={close} destroyOnHidden>
      {update.error ? <Alert type="error" showIcon title={t(errorMessageKey(update.error))} style={{ marginBottom: 16 }} /> : null}
      <Typography.Paragraph type="secondary">{text.help(setting)}</Typography.Paragraph>
      <Form form={form} layout="vertical" onFinish={submit} initialValues={{ value: Number(setting.value) }}>
        <Form.Item name="value" label={t('settings.fields.newValue')}
                   extra={`${t('settings.fields.range')}: ${setting.min} – ${setting.max}`}
                   rules={[{ required: true, message: t('org.validation.required') }]}>
          <InputNumber autoFocus min={Number(setting.min)} max={Number(setting.max)} precision={decimals}
                       step={decimals ? 0.5 : 1} style={{ width: 200 }}
                       addonAfter={unitKey(setting) ? t(unitKey(setting)!) : undefined} />
        </Form.Item>
      </Form>
    </Modal>
  )
}

/** The i18n key of a setting's unit (the caller translates: passing `t` around forces a deep key-type check). */
function unitKey(s: SettingView): `settings.items.${SettingId}.unit` | undefined {
  const id = settingId(s.key)
  return id ? `settings.items.${id}.unit` : undefined
}