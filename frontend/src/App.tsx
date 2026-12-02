import { Button, Flex, Result, Spin, Typography } from 'antd'
import { useTranslation } from 'react-i18next'
import { LoginPage } from './auth/LoginPage'
import { useLogout, useMe } from './auth/useAuth'

/** Temporary: login → "signed in" page → sign out. Routing and the real shell arrive in File 9. */
export default function App() {
  const { t } = useTranslation()
  const me = useMe()
  const logout = useLogout()

  if (me.isPending) {
    return (
      <Flex align="center" justify="center" style={{ minHeight: '100vh' }}>
        <Spin size="large" />
      </Flex>
    )
  }

  if (me.isError) {
    return (
      <Result
        status="error"
        title={t('errors.network')}
        extra={<Button onClick={() => void me.refetch()}>{t('errors.retry')}</Button>}
      />
    )
  }

  if (!me.data) {
    return <LoginPage />
  }

  return (
    <Flex vertical align="center" justify="center" gap="middle" style={{ minHeight: '100vh' }}>
      <Typography.Title>{t('app.name')}</Typography.Title>
      <Typography.Text>{t('home.signedInAs', { name: me.data.displayName })}</Typography.Text>
      <Button onClick={() => logout.mutate()} loading={logout.isPending}>
        {t('home.logout')}
      </Button>
    </Flex>
  )
}