import { Alert, Form, Input, Modal } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { ApiError } from '../api/errors'
import { errorMessageKey } from '../api/errorMessage'
import { type SupplierView, useCreateSupplier, useUpdateSupplier } from './procurementApi'

interface Values {
  code: string; name: string; panVatNo: string; ddaLicenseNo?: string; address?: string
  phone?: string; email?: string; contactPerson?: string
}

/** New supplier (supplier undefined) or edit one. The code is fixed once created. */
export function SupplierModal({ supplier, onClose }: { supplier?: SupplierView; onClose: () => void }) {
  const { t } = useTranslation()
  const [form] = Form.useForm<Values>()
  const create = useCreateSupplier()
  const update = useUpdateSupplier()
  const [problem, setProblem] = useState<unknown>()

  const save = (v: Values) => {
    setProblem(undefined)
    const onError = (e: unknown) => {
      setProblem(e)
      // SUPPLIER_INVALID / DUPLICATE_* name the field: mark it in the form too
      const field = e instanceof ApiError ? (e.problem as unknown as { field?: string }).field : undefined
      if (field) form.setFields([{ name: field as keyof Values, errors: [t(errorMessageKey(e))] }])
    }
    const common = { name: v.name, panVatNo: v.panVatNo, ddaLicenseNo: v.ddaLicenseNo, address: v.address,
      phone: v.phone, email: v.email, contactPerson: v.contactPerson }
    if (supplier) update.mutate({ id: supplier.id ?? 0, body: { ...common, version: supplier.version ?? 0 } }, { onSuccess: onClose, onError })
    else create.mutate({ ...common, code: v.code }, { onSuccess: onClose, onError })
  }

  return (
    <Modal open title={t(supplier ? 'suppliers.edit' : 'suppliers.new')} okText={t('suppliers.save')}
      confirmLoading={create.isPending || update.isPending} onCancel={onClose} onOk={() => form.submit()} destroyOnHidden>
      {problem ? <Alert type="error" showIcon style={{ marginBottom: 16 }} message={t(errorMessageKey(problem))} /> : null}
      <Form form={form} layout="vertical" onFinish={save} initialValues={supplier ? {
        code: supplier.code, name: supplier.name, panVatNo: supplier.panVatNo, ddaLicenseNo: supplier.ddaLicenseNo,
        address: supplier.address, phone: supplier.phone, email: supplier.email, contactPerson: supplier.contactPerson,
      } : undefined}>
        <Form.Item name="code" label={t('suppliers.fields.code')} rules={[{ required: true, max: 30 }]}>
          <Input disabled={!!supplier} />
        </Form.Item>
        <Form.Item name="name" label={t('suppliers.fields.name')} rules={[{ required: true, max: 200 }]}><Input /></Form.Item>
        <Form.Item name="panVatNo" label={t('suppliers.fields.panVatNo')} extra={t('suppliers.panHint')}
          rules={[{ required: true, max: 20 }]}><Input inputMode="numeric" /></Form.Item>
        <Form.Item name="ddaLicenseNo" label={t('suppliers.fields.ddaLicenseNo')} rules={[{ max: 50 }]}><Input /></Form.Item>
        <Form.Item name="address" label={t('suppliers.fields.address')} rules={[{ max: 300 }]}><Input /></Form.Item>
        <Form.Item name="phone" label={t('suppliers.fields.phone')} rules={[{ max: 20 }]}><Input /></Form.Item>
        <Form.Item name="email" label={t('suppliers.fields.email')} rules={[{ max: 254 }]}><Input type="email" /></Form.Item>
        <Form.Item name="contactPerson" label={t('suppliers.fields.contactPerson')} rules={[{ max: 100 }]}><Input /></Form.Item>
      </Form>
    </Modal>
  )
}