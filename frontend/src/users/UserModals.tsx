import { Alert, App as AntApp, Button, Form, Input, Modal, Select, Space } from 'antd'
import { useTranslation } from 'react-i18next'
import { useNavigate } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { ScopeFields } from './ScopeFields'
import { generateTemporaryPassword } from './tempPassword'
import { ROLE_CODES, type ScopeValues, type UserSummary, scopeFromValues } from './types'
import { useCreateUser, useGrantRole, useResetPassword, useUpdateProfile } from './usersApi'

function ErrorAlert({ error }: { error: unknown }) {
  const { t } = useTranslation()
  return error ? <Alert type="error" showIcon title={t(errorMessageKey(error))} style={{ marginBottom: 16 }} /> : null
}

function RoleSelect() {
  const { t } = useTranslation()
  return (
    <Form.Item name="roleCode" label={t('users.fields.role')} rules={[{ required: true, message: t('org.validation.required') }]}>
      <Select options={ROLE_CODES.map((code) => ({ value: code, label: t(`users.roles.${code}`) }))} />
    </Form.Item>
  )
}

/** Temporary password with a Generate button and the hand-over hint. */
function TemporaryPasswordField() {
  const { t } = useTranslation()
  const form = Form.useFormInstance()
  return (
    <Form.Item label={t('users.fields.temporaryPassword')} extra={t('users.tempPasswordHint')} required>
      <Space.Compact style={{ width: '100%' }}>
        <Form.Item name="temporaryPassword" noStyle rules={[{ required: true, message: t('org.validation.required') }]}>
          <Input autoComplete="off" />
        </Form.Item>
        <Button onClick={() => form.setFieldValue('temporaryPassword', generateTemporaryPassword())}>
          {t('users.generate')}
        </Button>
      </Space.Compact>
    </Form.Item>
  )
}

type CreateValues = ScopeValues & {
  username: string; displayName: string; email?: string; temporaryPassword: string; roleCode: string
}

export function CreateUserModal({ open, onClose }: { open: boolean; onClose: () => void }) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const navigate = useNavigate()
  const [form] = Form.useForm<CreateValues>()
  const create = useCreateUser()
  const close = () => { create.reset(); onClose() }

  const submit = (v: CreateValues) => {
    if (create.isPending) return
    create.mutate(
      { username: v.username, displayName: v.displayName, email: v.email, temporaryPassword: v.temporaryPassword,
        grants: [{ roleCode: v.roleCode, scope: scopeFromValues(v) }] },
      { onSuccess: (created) => { void message.success(t('users.created')); close(); navigate(`/users/${created.user?.id}`) } },
    )
  }

  return (
    <Modal open={open} title={t('users.newUser')} okText={t('users.save')} cancelText={t('users.cancel')}
           confirmLoading={create.isPending} onOk={() => form.submit()} onCancel={close} destroyOnHidden>
      <ErrorAlert error={create.error} />
      <Form form={form} layout="vertical" onFinish={submit}
            initialValues={{ temporaryPassword: generateTemporaryPassword() }}>
        <Form.Item name="username" label={t('users.fields.username')} rules={[{ required: true, message: t('org.validation.required') }]}>
          <Input autoFocus autoComplete="off" />
        </Form.Item>
        <Form.Item name="displayName" label={t('users.fields.displayName')} rules={[{ required: true, message: t('org.validation.required') }]}>
          <Input />
        </Form.Item>
        <Form.Item name="email" label={t('users.fields.email')} rules={[{ type: 'email', message: t('org.validation.email') }]}>
          <Input inputMode="email" />
        </Form.Item>
        <TemporaryPasswordField />
        <RoleSelect />
        <ScopeFields form={form} />
      </Form>
    </Modal>
  )
}

export function GrantRoleModal({ open, onClose, userId }: { open: boolean; onClose: () => void; userId: number }) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const [form] = Form.useForm<ScopeValues & { roleCode: string }>()
  const grant = useGrantRole(userId)
  const close = () => { grant.reset(); onClose() }

  return (
    <Modal open={open} title={t('users.addRole')} okText={t('users.save')} cancelText={t('users.cancel')}
           confirmLoading={grant.isPending} onOk={() => form.submit()} onCancel={close} destroyOnHidden>
      <ErrorAlert error={grant.error} />
      <Form form={form} layout="vertical" onFinish={(v) => {
        if (grant.isPending) return
        grant.mutate({ roleCode: v.roleCode, scope: scopeFromValues(v) },
          { onSuccess: () => { void message.success(t('users.roleAdded')); close() } })
      }}>
        <RoleSelect />
        <ScopeFields form={form} />
      </Form>
    </Modal>
  )
}

export function EditProfileModal({ open, onClose, user }: { open: boolean; onClose: () => void; user: UserSummary }) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const [form] = Form.useForm<{ displayName: string; email?: string }>()
  const update = useUpdateProfile(user.id as number)
  const close = () => { update.reset(); onClose() }

  return (
    <Modal open={open} title={t('users.editProfile')} okText={t('users.save')} cancelText={t('users.cancel')}
           confirmLoading={update.isPending} onOk={() => form.submit()} onCancel={close} destroyOnHidden>
      <ErrorAlert error={update.error} />
      <Form form={form} layout="vertical" initialValues={{ displayName: user.displayName, email: user.email }}
            onFinish={(v) => {
              if (update.isPending) return
              // version: the user record as shown; a stale one gets 409 → "someone else changed this"
              update.mutate({ displayName: v.displayName, email: v.email, version: user.version ?? 0 },
                { onSuccess: () => { void message.success(t('users.saved')); close() } })
            }}>
        <Form.Item name="displayName" label={t('users.fields.displayName')} rules={[{ required: true, message: t('org.validation.required') }]}>
          <Input autoFocus />
        </Form.Item>
        <Form.Item name="email" label={t('users.fields.email')} rules={[{ type: 'email', message: t('org.validation.email') }]}>
          <Input inputMode="email" />
        </Form.Item>
      </Form>
    </Modal>
  )
}

export function ResetPasswordModal({ open, onClose, userId }: { open: boolean; onClose: () => void; userId: number }) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const [form] = Form.useForm<{ temporaryPassword: string }>()
  const reset = useResetPassword(userId)
  const close = () => { reset.reset(); onClose() }

  return (
    <Modal open={open} title={t('users.resetPassword')} okText={t('users.confirm')} cancelText={t('users.cancel')}
           confirmLoading={reset.isPending} onOk={() => form.submit()} onCancel={close} destroyOnHidden>
      <ErrorAlert error={reset.error} />
      <Form form={form} layout="vertical" initialValues={{ temporaryPassword: generateTemporaryPassword() }}
            onFinish={(v) => {
              if (reset.isPending) return
              reset.mutate(v.temporaryPassword, { onSuccess: () => { void message.success(t('users.resetDone')); close() } })
            }}>
        <TemporaryPasswordField />
      </Form>
    </Modal>
  )
}