import { Alert, App as AntApp, Form, Input, Modal, Switch } from 'antd'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import { useCreateCompany, useUpdateCompany } from './orgApi'
import type { Company, CreateCompany } from './types'
import { useOrgRules } from './useOrgRules'

type Values = CreateCompany & { active?: boolean }

/** New company (company = undefined) or edit. Code and PAN are fixed after creation. */
export function CompanyFormModal({ open, onClose, company }: { open: boolean; onClose: () => void; company?: Company }) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const rules = useOrgRules()
  const [form] = Form.useForm<Values>()
  const create = useCreateCompany()
  const update = useUpdateCompany(company?.id ?? 0)
  const mutation = company ? update : create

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
    const common = { name: v.name, legalName: v.legalName, ddaLicenseNo: v.ddaLicenseNo, address: v.address, phone: v.phone, email: v.email }
    if (company) {
      update.mutate({ ...common, active: v.active ?? true, version: company.version ?? 0 }, { onSuccess: saved })
    } else {
      create.mutate({ ...common, code: v.code, panVatNo: v.panVatNo }, { onSuccess: saved })
    }
  }

  return (
    <Modal
      open={open}
      title={company ? t('org.editCompany') : t('org.newCompany')}
      okText={t('org.save')}
      cancelText={t('org.cancel')}
      confirmLoading={mutation.isPending}
      onOk={() => form.submit()}
      onCancel={close}
      destroyOnHidden
    >
      {mutation.isError && (
        <Alert type="error" showIcon title={t(errorMessageKey(mutation.error))} style={{ marginBottom: 16 }} />
      )}
      {/* key: a reloaded version (after a conflict) re-fills the form with the latest values */}
      <Form key={company ? `${company.id}-${company.version}` : 'new'} form={form} layout="vertical"
            initialValues={company ?? {}} onFinish={submit}>
        <Form.Item name="code" label={t('org.fields.code')} extra={company ? undefined : t('org.hints.code')}
                   rules={company ? [] : [rules.required, rules.code]}>
          <Input disabled={!!company} autoFocus={!company} />
        </Form.Item>
        <Form.Item name="name" label={t('org.fields.name')} rules={[rules.required]}>
          <Input autoFocus={!!company} />
        </Form.Item>
        <Form.Item name="legalName" label={t('org.fields.legalName')}>
          <Input />
        </Form.Item>
        <Form.Item name="panVatNo" label={t('org.fields.panVatNo')} extra={company ? undefined : t('org.hints.panVatNo')}
                   rules={company ? [] : [rules.required, rules.pan]}>
          <Input disabled={!!company} inputMode="numeric" maxLength={9} />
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
        <Form.Item name="email" label={t('org.fields.email')} rules={[rules.email]}>
          <Input inputMode="email" />
        </Form.Item>
        {company && (
          <Form.Item name="active" label={t('org.fields.active')} valuePropName="checked">
            <Switch />
          </Form.Item>
        )}
      </Form>
    </Modal>
  )
}