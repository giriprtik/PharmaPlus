import { Alert, App as AntApp, Form, Input, Modal, Select, Switch } from 'antd'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import { useCreateLocation, useUpdateLocation } from './orgApi'
import { type CreateLocation, LOCATION_TYPES, NO_SALE_TYPES, type OrgLocation } from './types'
import { useOrgRules } from './useOrgRules'

type Values = CreateLocation & { active?: boolean }

export function LocationFormModal({ open, onClose, companyId, branchId, location }: {
  open: boolean
  onClose: () => void
  companyId: number
  branchId: number
  location?: OrgLocation
}) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const rules = useOrgRules()
  const [form] = Form.useForm<Values>()
  const type = Form.useWatch('type', form)
  const create = useCreateLocation(companyId, branchId)
  const update = useUpdateLocation(companyId, branchId, location?.id ?? 0)
  const mutation = location ? update : create
  const saleBlocked = !!type && NO_SALE_TYPES.includes(type)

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
    if (location) {
      update.mutate(
        { name: v.name, allowsSale: v.allowsSale, active: v.active ?? true, version: location.version ?? 0 },
        { onSuccess: saved },
      )
    } else {
      create.mutate({ code: v.code, name: v.name, type: v.type, allowsSale: v.allowsSale }, { onSuccess: saved })
    }
  }

  return (
    <Modal open={open} title={location ? t('org.editLocation') : t('org.newLocation')} okText={t('org.save')}
           cancelText={t('org.cancel')} confirmLoading={mutation.isPending} onOk={() => form.submit()}
           onCancel={close} destroyOnHidden>
      {mutation.isError && (
        <Alert type="error" showIcon title={t(errorMessageKey(mutation.error))} style={{ marginBottom: 16 }} />
      )}
      <Form
        key={location ? `${location.id}-${location.version}` : 'new'}
        form={form}
        layout="vertical"
        initialValues={location ?? { type: 'RETAIL_STORE', allowsSale: true }}
        onValuesChange={(changed: Partial<Values>) => {
          if (changed.type && NO_SALE_TYPES.includes(changed.type)) form.setFieldValue('allowsSale', false)
        }}
        onFinish={submit}
      >
        <Form.Item name="code" label={t('org.fields.code')} extra={location ? undefined : t('org.hints.code')}
                   rules={location ? [] : [rules.required, rules.code]}>
          <Input disabled={!!location} autoFocus={!location} />
        </Form.Item>
        <Form.Item name="name" label={t('org.fields.name')} rules={[rules.required]}>
          <Input autoFocus={!!location} />
        </Form.Item>
        <Form.Item name="type" label={t('org.fields.type')} rules={[rules.required]}>
          <Select disabled={!!location}
                  options={LOCATION_TYPES.map((value) => ({ value, label: t(`org.locationTypes.${value}`) }))} />
        </Form.Item>
        <Form.Item name="allowsSale" label={t('org.fields.allowsSale')} valuePropName="checked"
                   extra={saleBlocked ? t('org.hints.allowsSale') : undefined}>
          <Switch disabled={saleBlocked} />
        </Form.Item>
        {location && (
          <Form.Item name="active" label={t('org.fields.active')} valuePropName="checked">
            <Switch />
          </Form.Item>
        )}
      </Form>
    </Modal>
  )
}