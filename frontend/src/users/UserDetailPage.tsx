import { EditOutlined, KeyOutlined, PlusOutlined, StopOutlined, UnlockOutlined, CheckOutlined } from '@ant-design/icons'
import { App as AntApp, Button, Card, Descriptions, Result, Space, Spin, Table, type TableColumnsType } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { Permission, can, hasGlobal } from '../auth/permissions'
import { useMe } from '../auth/useAuth'
import { PageTitle } from '../components/PageTitle'
import { RoleLabel, ScopeLabel, UserStatusTags } from './UserLabels'
import { EditProfileModal, GrantRoleModal, ResetPasswordModal } from './UserModals'
import type { GrantView } from './types'
import { useActivateUser, useDeactivateUser, useRevokeRole, useUnlockUser, useUser } from './usersApi'

export function UserDetailPage() {
  const { t } = useTranslation()
  const { message, modal } = AntApp.useApp()
  const userId = Number(useParams().userId)
  const { data: me } = useMe()
  const detail = useUser(userId)
  const revoke = useRevokeRole(userId)
  const unlock = useUnlockUser(userId)
  const deactivate = useDeactivateUser(userId)
  const activate = useActivateUser(userId)
  const [editing, setEditing] = useState(false)
  const [resetting, setResetting] = useState(false)
  const [granting, setGranting] = useState(false)

  if (detail.isPending) return <Spin />
  if (detail.isError || !detail.data?.user) return <Result status="warning" title={t(errorMessageKey(detail.error))} />
  const user = detail.data.user
  const canManage = can(me, Permission.USER_MANAGE)
  const isSelf = me?.userId === user.id                     // R6: no self-harm buttons
  const failed = (error: unknown) => void message.error(t(errorMessageKey(error)))

  const confirmDeactivate = () => modal.confirm({
    title: t('users.deactivate'),
    content: t('users.deactivateConfirm', { name: user.displayName ?? user.username }),
    okText: t('users.confirm'), cancelText: t('users.cancel'), okButtonProps: { danger: true },
    onOk: () => deactivate.mutateAsync().then(() => void message.success(t('users.deactivated')), failed),
  })

  const confirmRevoke = (grant: GrantView) => modal.confirm({
    title: t('users.revoke'), content: t('users.revokeConfirm'),
    okText: t('users.confirm'), cancelText: t('users.cancel'), okButtonProps: { danger: true },
    onOk: () => revoke.mutateAsync(grant.id as number).then(() => void message.success(t('users.roleRevoked')), failed),
  })

  const grantColumns: TableColumnsType<GrantView> = [
    { title: t('users.fields.role'), dataIndex: 'roleCode', render: (code: string) => <RoleLabel code={code} /> },
    { title: t('users.fields.scope'), key: 'scope', render: (_: unknown, g) => <ScopeLabel grant={g} /> },
    ...(canManage && !isSelf ? [{
      title: t('users.fields.actions'), key: 'actions',
      render: (_: unknown, g: GrantView) => (
        <Button size="small" danger onClick={() => confirmRevoke(g)}>{t('users.revoke')}</Button>
      ),
    }] : []),
  ]

  return (
    <>
      <PageTitle
        breadcrumb={[{ title: <Link to="/users">{t('users.title')}</Link> }, { title: user.username }]}
        title={user.displayName ?? user.username}
        extra={
          <Space wrap>
            {hasGlobal(me, Permission.AUDIT_READ) && (
              <Link to={`/audit?actorId=${user.id}`}><Button>{t('users.auditTrail')}</Button></Link>
            )}
            {canManage && <Button icon={<EditOutlined />} onClick={() => setEditing(true)}>{t('users.editProfile')}</Button>}
            {canManage && !isSelf && <Button icon={<KeyOutlined />} onClick={() => setResetting(true)}>{t('users.resetPassword')}</Button>}
            {canManage && user.locked && (
              <Button icon={<UnlockOutlined />} loading={unlock.isPending}
                      onClick={() => unlock.mutate(undefined, { onSuccess: () => void message.success(t('users.unlocked')), onError: failed })}>
                {t('users.unlock')}
              </Button>
            )}
            {canManage && !isSelf && (user.active
              ? <Button danger icon={<StopOutlined />} onClick={confirmDeactivate}>{t('users.deactivate')}</Button>
              : <Button icon={<CheckOutlined />} loading={activate.isPending}
                        onClick={() => activate.mutate(undefined, { onSuccess: () => void message.success(t('users.activated')), onError: failed })}>
                  {t('users.activate')}
                </Button>)}
          </Space>
        }
      />

      <Descriptions bordered size="small" column={{ xs: 1, md: 2 }} items={[
        { key: 'username', label: t('users.fields.username'), children: user.username },
        { key: 'email', label: t('users.fields.email'), children: user.email },
        { key: 'status', label: t('users.fields.status'), children: <UserStatusTags user={user} /> },
        { key: 'lastLogin', label: t('users.fields.lastLogin'),
          children: user.lastLoginAt ? new Date(user.lastLoginAt).toLocaleString() : t('users.never') },
      ]} />

      <Card title={t('users.grants')} style={{ marginTop: 24 }}
            extra={canManage && !isSelf && (
              <Button icon={<PlusOutlined />} onClick={() => setGranting(true)}>{t('users.addRole')}</Button>
            )}>
        <Table rowKey="id" size="small" columns={grantColumns} dataSource={detail.data.grants} pagination={false} />
      </Card>

      <EditProfileModal open={editing} user={user} onClose={() => setEditing(false)} />
      <ResetPasswordModal open={resetting} userId={userId} onClose={() => setResetting(false)} />
      <GrantRoleModal open={granting} userId={userId} onClose={() => setGranting(false)} />
    </>
  )
}