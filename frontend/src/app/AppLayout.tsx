import { ApartmentOutlined, TeamOutlined, HomeOutlined, KeyOutlined, LogoutOutlined, UserOutlined, SettingOutlined, AuditOutlined, CalendarOutlined, NumberOutlined, DatabaseOutlined, MedicineBoxOutlined } from '@ant-design/icons'
import { Button, Dropdown, Layout, Menu, Space, Spin, Typography, theme as antTheme } from 'antd'
import { Suspense, type ReactNode } from 'react'
import { useTranslation } from 'react-i18next'
import { Outlet, useLocation, useNavigate } from 'react-router'
import { IdleWarning } from '../auth/IdleWarning'
import { can, hasGlobal } from '../auth/permissions'
import { type CurrentUser, useLogout } from '../auth/useAuth'
import { NAV_ITEMS } from './navigation'
import { ReadinessBanner } from '../platform/ReadinessBanner'
import { TodayBadge } from '../platform/TodayBadge'

const ICONS: Record<string, ReactNode> = {
  '/': <HomeOutlined />,
  '/companies': <ApartmentOutlined />,
  '/users': <TeamOutlined />,
  '/settings': <SettingOutlined />,
  '/audit': <AuditOutlined />,
  '/calendar': <CalendarOutlined />,
  '/numbering': <NumberOutlined />,
  '/catalog': <DatabaseOutlined />,
  '/products': <MedicineBoxOutlined />,
}

/** The frame around every page: sidebar (filtered by permission), header with the user menu, idle warning. */
export function AppLayout({ user }: { user: CurrentUser }) {
  const { t } = useTranslation()
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const logout = useLogout()
  const { token } = antTheme.useToken()

  const items = NAV_ITEMS
    .filter((item) => !item.permission
    || (item.global ? hasGlobal(user, item.permission) : can(user, item.permission)))
    .map((item) => ({ key: item.path, icon: ICONS[item.path], label: t(item.labelKey) }))

  // "/companies/7/branches" highlights "Organization"; "/" only highlights Home when exactly on it.
  const selected = items.find((item) => item.key !== '/' && pathname.startsWith(item.key))?.key
    ?? (pathname === '/' ? '/' : undefined)

  return (
    <Layout style={{ minHeight: '100vh' }}>
      <Layout.Sider breakpoint="lg" collapsedWidth={0} theme="light">
        <Typography.Title level={4} style={{ margin: 16 }}>{t('app.name')}</Typography.Title>
        <Menu
          mode="inline"
          selectedKeys={selected ? [selected] : []}
          items={items}
          onClick={({ key }) => navigate(key)}
        />
      </Layout.Sider>

      <Layout>
        <Layout.Header
          style={{ background: token.colorBgContainer, display: 'flex', justifyContent: 'flex-end', alignItems: 'center', paddingInline: 24 }}
        >
          <Space size="large">
          <TodayBadge />
          <Dropdown
            trigger={['click']}
            menu={{
              items: [
                { key: 'password', icon: <KeyOutlined />, label: t('userMenu.changePassword') },
                { type: 'divider' },
                { key: 'logout', icon: <LogoutOutlined />, label: t('userMenu.logout') },
              ],
              onClick: ({ key }) => (key === 'logout' ? logout.mutate() : navigate('/account/password')),
            }}
          >
            <Button type="text" icon={<UserOutlined />}>{user.displayName ?? user.username}</Button>
          </Dropdown>
          </Space>
        </Layout.Header>

        <Layout.Content style={{ padding: 24 }}>
          <ReadinessBanner />
          <Suspense fallback={<Spin style={{ display: 'block', marginTop: 48 }} />}>
            <Outlet />
          </Suspense>
        </Layout.Content>
    </Layout>
      <IdleWarning />
    </Layout>
  )
}