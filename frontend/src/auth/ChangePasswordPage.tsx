import { Alert, App as AntApp, Button, Card, Flex, Form, Input, Typography } from 'antd'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import { ApiError } from '../api/errors'
import { policyFailure } from './passwordPolicy'
import { useChangePassword, useLogout } from './useAuth'

const PASSWORD_MAX = 128   // mirrors IdentityLimits.PASSWORD_INPUT_MAX; the real rules come from the server

interface FormValues {
  currentPassword: string
  newPassword: string
  confirmPassword: string
}

function isCurrentIncorrect(error: unknown): boolean {
  return error instanceof ApiError && error.code === 'CURRENT_PASSWORD_INCORRECT'
}

/** Used forced (must change before using the app) and voluntarily from the user menu. */
export function ChangePasswordPage({ forced = false }: { forced?: boolean }) {
  const { t } = useTranslation()
  const { message } = AntApp.useApp()
  const [form] = Form.useForm<FormValues>()
  const change = useChangePassword()
  const logout = useLogout()

  const policy = policyFailure(change.error)
  const otherError = change.isError && !policy && !isCurrentIncorrect(change.error)

  const submit = ({ currentPassword, newPassword }: FormValues) => {
    if (change.isPending) {
      return
    }
    change.mutate(
      { currentPassword, newPassword },
      {
        onSuccess: () => {
          form.resetFields()
          void message.success(t('password.changed'))
        },
        onError: (error) => {
          if (isCurrentIncorrect(error)) {
            form.setFields([{ name: 'currentPassword', value: '', errors: [t('password.currentIncorrect')] }])
          }
        },
      },
    )
  }

  return (
    <Flex align="center" justify="center" style={{ minHeight: forced ? '100vh' : undefined, padding: 16 }}>
      <Card style={{ width: 420, maxWidth: '100%' }}>
        <Typography.Title level={3} style={{ marginTop: 0 }}>{t('password.title')}</Typography.Title>
        {forced && <Typography.Paragraph>{t('password.forcedIntro')}</Typography.Paragraph>}
        <Typography.Paragraph type="secondary">{t('password.guidance')}</Typography.Paragraph>

        {policy && policy.rules.length > 0 && (
          <Alert
            type="warning"
            showIcon
            title={t('password.rulesTitle')}
            description={
              <ul style={{ margin: 0, paddingInlineStart: 20 }}>
                {policy.rules.map((rule) => (
                  <li key={rule}>
                    {t(`password.rules.${rule}`, { minLength: policy.minLength, maxBytes: policy.maxBytes })}
                  </li>
                ))}
              </ul>
            }
            style={{ marginBottom: 16 }}
          />
        )}
        {otherError && (
          <Alert type="error" showIcon title={t(errorMessageKey(change.error))} style={{ marginBottom: 16 }} />
        )}

        <Form form={form} layout="vertical" requiredMark={false} onFinish={submit}>
          <Form.Item
            name="currentPassword"
            label={t('password.current')}
            rules={[{ required: true, message: t('password.currentRequired') }, { max: PASSWORD_MAX }]}
          >
            <Input.Password autoComplete="current-password" autoFocus />
          </Form.Item>

          <Form.Item
            name="newPassword"
            label={t('password.new')}
            rules={[{ required: true, message: t('password.newRequired') }, { max: PASSWORD_MAX }]}
          >
            <Input.Password autoComplete="new-password" />
          </Form.Item>

          <Form.Item
            name="confirmPassword"
            label={t('password.confirm')}
            dependencies={['newPassword']}
            rules={[
              { required: true, message: t('password.confirmRequired') },
              ({ getFieldValue }) => ({
                validator: (_, value) =>
                  !value || value === getFieldValue('newPassword')
                    ? Promise.resolve()
                    : Promise.reject(new Error(t('password.mismatch'))),
              }),
            ]}
          >
            <Input.Password autoComplete="new-password" />
          </Form.Item>

          <Button type="primary" htmlType="submit" block loading={change.isPending}>
            {t('password.submit')}
          </Button>
          {forced && (
            <Button type="link" block onClick={() => logout.mutate()} style={{ marginTop: 8 }}>
              {t('home.logout')}
            </Button>
          )}
        </Form>
      </Card>
    </Flex>
  )
}