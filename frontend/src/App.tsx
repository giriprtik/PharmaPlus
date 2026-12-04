import { Button, Flex, Result, Spin } from 'antd'
import { useTranslation } from 'react-i18next'
import { Route, Routes } from 'react-router'
import { AppLayout } from './app/AppLayout'
import { ChangePasswordPage } from './auth/ChangePasswordPage'
import { LoginPage } from './auth/LoginPage'
import { Permission } from './auth/permissions'
import { RequirePermission } from './auth/RequirePermission'
import { useMe } from './auth/useAuth'
import { CompaniesPage } from './organization/CompaniesPage'
import { HomePage } from './pages/HomePage'
import { NotFoundPage } from './pages/NotFoundPage'
import { Outlet } from 'react-router'
import { BranchDetailPage } from './organization/BranchDetailPage'
import { CompanyDetailPage } from './organization/CompanyDetailPage'
import { UserDetailPage } from './users/UserDetailPage'
import { UsersPage } from './users/UsersPage'
import { SettingsPage } from './platform/SettingsPage'
import { AuditPage } from './platform/AuditPage'
import { CalendarPage } from './platform/CalendarPage'
import { NumberingPage } from './platform/NumberingPage'

/**
 * Who sees what:
 *  loading → spinner · server unreachable → retry · logged out → login (any URL; you stay on it after login)
 *  must change password → that page only · otherwise → the app with its routes.
 */
export default function App() {
  const { t } = useTranslation()
  const me = useMe()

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

  if (me.data.mustChangePassword) {
    return <ChangePasswordPage forced />
  }

  return (
    <Routes>
    <Route element={<AppLayout user={me.data} />}>
      <Route index element={<HomePage />} />

      <Route
        path="companies"
        element={
          <RequirePermission permission={Permission.ORGANIZATION_READ}>
            <Outlet />
          </RequirePermission>
        }
      >
        <Route index element={<CompaniesPage />} />
        <Route path=":companyId" element={<CompanyDetailPage />} />
        <Route path=":companyId/branches/:branchId" element={<BranchDetailPage />} />
      </Route>

      <Route
        path="users"
        element={
          <RequirePermission permission={Permission.USER_READ}>
            <Outlet />
          </RequirePermission>
        }
      >
        <Route index element={<UsersPage />} />
        <Route path=":userId" element={<UserDetailPage />} />
      </Route>

      <Route
        path="settings"
        element={
          <RequirePermission permission={Permission.SETTINGS_MANAGE}>
            <SettingsPage />
          </RequirePermission>
        }
      />

      <Route
          path="audit"
          element={
            <RequirePermission permission={Permission.AUDIT_READ}>
              <AuditPage />
            </RequirePermission>
          }
      />

      <Route
          path="calendar"
          element={
            <RequirePermission permission={Permission.SETTINGS_MANAGE}>
              <CalendarPage />
            </RequirePermission>
          }
      />

      <Route
          path="numbering"
          element={
            <RequirePermission permission={Permission.NUMBERING_MANAGE}>
              <NumberingPage />
            </RequirePermission>
          }
      />

      <Route path="account/password" element={<ChangePasswordPage />} />
      <Route path="*" element={<NotFoundPage />} />
    </Route>
  </Routes>
  )
}