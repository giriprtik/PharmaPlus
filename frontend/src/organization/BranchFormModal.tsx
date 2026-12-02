import { Alert, App as AntApp, Form, Input, Modal, Switch } from 'antd'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import { useCreateBranch, useUpdateBranch } from './orgApi'
import type { Branch, CreateBranch } from './types'
import { useOrgRules } from './useOrgRules'

type Values = CreateBranch & { active?: boolean }

export function BranchFormModal({ open, onClose, companyId, branch }: {
  open: boolean
  onClose: () => void
  companyId: number
  branch?: Branch
}) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const rules = useOrgRules()
  const [form] = Form.useForm<Values>()
  const create = useCreateBranch(companyId)
  const update = useUpdateBranch(companyId, branch?.id ?? 0)
  const mutation = branch ? update : create

  const close = () => {
    create.reset()
    update.reset()
    onClose()
  }
  const saved = () => {
    void message.success(t('org.saved'))
    close()
  }

  const submit = (v: Values) => {
    if (mutation.isPending) return
    const common = { name: v.name, ddaLicenseNo: v.ddaLicenseNo, address: v.address, phone: v.phone }
    if (branch) {
      update.mutate({ ...common, active: v.active ?? true, version: branch.version ?? 0 }, { onSuccess: saved })
    } else {
      create.mutate({ ...common, code: v.code }, { onSuccess: saved })
    }
  }

  return (
    <Modal open={open} title={branch ? t('org.editBranch') : t('org.newBranch')} okText={t('org.save')}
           cancelText={t('org.cancel')} confirmLoading={mutation.isPending} onOk={() => form.submit()}
           onCancel={close} destroyOnHidden>
      {mutation.isError && (
        <Alert type="error" showIcon title={t(errorMessageKey(mutation.error))} style={{ marginBottom: 16 }} />
      )}
      <Form key={branch ? `${branch.id}-${branch.version}` : 'new'} form={form} layout="vertical"
            initialValues={branch ?? {}} onFinish={submit}>
        <Form.Item name="code" label={t('org.fields.code')} extra={branch ? undefined : t('org.hints.code')}
                   rules={branch ? [] : [rules.required, rules.code]}>
          <Input disabled={!!branch} autoFocus={!branch} />
        </Form.Item>
        <Form.Item name="name" label={t('org.fields.name')} rules={[rules.required]}>
          <Input autoFocus={!!branch} />
        </Form.Item>
        <Form.Item name="ddaLicenseNo" label={t('org.fields.ddaLicenseNo')}>
          <Input />
        </Form.Item>
        <Form.Item name="address" label={t('org.fields.address')}>
          <Input.TextArea rows={2} />
        </Form.Item>
        <Form.Item name="phone" label={t('org.fields.phone')}>
          <Input inputMode="tel" />
        </Form.Item>
        {branch && (
          <Form.Item name="active" label={t('org.fields.active')} valuePropName="checked">
            <Switch />
          </Form.Item>
        )}
      </Form>
    </Modal>
  )
}