import { Alert, Button, Card, Flex, Form, Input, Typography } from 'antd'
import { useTranslation } from 'react-i18next'
import { errorMessageKey } from '../api/errorMessage'
import { type LoginRequest, useLogin } from './useAuth'

// Mirrors IdentityLimits on the backend (USERNAME_MAX, PASSWORD_INPUT_MAX).
const USERNAME_MAX = 50
const PASSWORD_MAX = 128

export function LoginPage() {
  const { t } = useTranslation()
  const [form] = Form.useForm<LoginRequest>()
  const login = useLogin()

  const submit = (values: LoginRequest) => {
    if (login.isPending) {
      return                                   // Enter pressed twice: send once
    }
    login.mutate(values, {
      onError: () => form.setFieldValue('password', ''),   // keep the username, retype the password
    })
  }

  return (
    <Flex align="center" justify="center" style={{ minHeight: '100vh', padding: 16 }}>
      <Card style={{ width: 360, maxWidth: '100%' }}>
        <Typography.Title level={3} style={{ marginTop: 0 }}>{t('app.name')}</Typography.Title>
        <Typography.Paragraph type="secondary">{t('login.subtitle')}</Typography.Paragraph>

        {login.isError && (
          <Alert
            type="error"
            showIcon
            title={t(errorMessageKey(login.error))}
            description={t('login.lockoutHint')}
            style={{ marginBottom: 16 }}
          />
        )}

        <Form form={form} layout="vertical" requiredMark={false} onFinish={submit}>
          <Form.Item
            name="username"
            label={t('login.username')}
            rules={[
              { required: true, whitespace: true, message: t('login.usernameRequired') },
              { max: USERNAME_MAX },
            ]}
          >
            <Input autoComplete="username" autoFocus />
          </Form.Item>

          <Form.Item
            name="password"
            label={t('login.password')}
            rules={[
              { required: true, message: t('login.passwordRequired') },
              { max: PASSWORD_MAX },
            ]}
          >
            <Input.Password autoComplete="current-password" />
          </Form.Item>

          <Button type="primary" htmlType="submit" block loading={login.isPending}>
            {t('login.submit')}
          </Button>
        </Form>
      </Card>
    </Flex>
  )
}