import { PlusOutlined } from '@ant-design/icons'
import { Alert, Button, Input, Table, type TableColumnsType } from 'antd'
import { useMemo, useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { Permission, can } from '../auth/permissions'
import { useMe } from '../auth/useAuth'
import { PageTitle } from '../components/PageTitle'
import { UserStatusTags } from './UserLabels'
import { CreateUserModal } from './UserModals'
import type { UserSummary } from './types'
import { useUsers } from './usersApi'

export function UsersPage() {
  const { t } = useTranslation()
  const { data: me } = useMe()
  const users = useUsers()
  const [search, setSearch] = useState('')
  const [creating, setCreating] = useState(false)

  const shown = useMemo(() => {
    const q = search.trim().toLowerCase()
    return (users.data ?? []).filter((u) => !q || u.username?.includes(q) || u.displayName?.toLowerCase().includes(q))
  }, [users.data, search])

  const columns: TableColumnsType<UserSummary> = [
    { title: t('users.fields.username'), dataIndex: 'username',
      render: (username: string, u) => <Link to={`/users/${u.id}`}>{username}</Link> },
    { title: t('users.fields.displayName'), dataIndex: 'displayName' },
    { title: t('users.fields.status'), key: 'status', render: (_: unknown, u) => <UserStatusTags user={u} /> },
    { title: t('users.fields.lastLogin'), dataIndex: 'lastLoginAt',
      render: (at?: string) => (at ? new Date(at).toLocaleString() : t('users.never')) },
  ]

  return (
    <>
      <PageTitle
        title={t('users.title')}
        extra={can(me, Permission.USER_MANAGE) && (
          <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreating(true)}>{t('users.newUser')}</Button>
        )}
      />
      <Input.Search allowClear placeholder={t('users.search')} onChange={(e) => setSearch(e.target.value)}
                    style={{ maxWidth: 360, marginBottom: 16 }} />
      {users.isError && <Alert type="error" showIcon title={t(errorMessageKey(users.error))} style={{ marginBottom: 16 }} />}
      <Table rowKey="id" columns={columns} dataSource={shown} loading={users.isPending}
             pagination={{ pageSize: 25, hideOnSinglePage: true }} />
      <CreateUserModal open={creating} onClose={() => setCreating(false)} />
    </>
  )
}