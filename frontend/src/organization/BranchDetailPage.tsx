import { EditOutlined, PlusOutlined } from '@ant-design/icons'
import { Button, Card, Descriptions, Result, Spin, Table, type TableColumnsType, Tag } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { Permission, can } from '../auth/permissions'
import { useMe } from '../auth/useAuth'
import { PageTitle } from '../components/PageTitle'
import { StatusTag } from '../components/StatusTag'
import { BranchFormModal } from './BranchFormModal'
import { LocationFormModal } from './LocationFormModal'
import { useBranch, useCompany, useLocations } from './orgApi'
import type { LocationType, OrgLocation } from './types'

export function BranchDetailPage() {
  const { t } = useTranslation()
  const params = useParams()
  const companyId = Number(params.companyId)
  const branchId = Number(params.branchId)
  const { data: me } = useMe()
  const company = useCompany(companyId)
  const branch = useBranch(companyId, branchId)
  const locations = useLocations(companyId, branchId)
  const [editingBranch, setEditingBranch] = useState(false)
  const [creatingLocation, setCreatingLocation] = useState(false)
  const [editingLocation, setEditingLocation] = useState<OrgLocation>()

  if (branch.isPending) return <Spin />
  if (branch.isError || !branch.data) return <Result status="warning" title={t(errorMessageKey(branch.error))} />
  const b = branch.data
  const canManageLocations = can(me, Permission.LOCATION_MANAGE)

  const columns: TableColumnsType<OrgLocation> = [
    { title: t('org.fields.code'), dataIndex: 'code' },
    { title: t('org.fields.name'), dataIndex: 'name' },
    { title: t('org.fields.type'), dataIndex: 'type',
      render: (type: LocationType) => t(`org.locationTypes.${type}`) },
    { title: t('org.fields.allowsSale'), dataIndex: 'allowsSale',
      render: (allowed: boolean) => (allowed ? <Tag color="blue">{t('org.yes')}</Tag> : <Tag>{t('org.no')}</Tag>) },
    { title: t('org.fields.status'), dataIndex: 'active', render: (active: boolean) => <StatusTag active={active} /> },
    ...(canManageLocations
      ? [{ title: t('org.fields.actions'), key: 'actions',
           render: (_: unknown, location: OrgLocation) => (
             <Button size="small" icon={<EditOutlined />} onClick={() => setEditingLocation(location)}>{t('org.edit')}</Button>
           ) }]
      : []),
  ]

  return (
    <>
      <PageTitle
        breadcrumb={[
          { title: <Link to="/companies">{t('org.companies')}</Link> },
          { title: <Link to={`/companies/${companyId}`}>{company.data?.name ?? '…'}</Link> },
          { title: b.name },
        ]}
        title={b.name}
        extra={can(me, Permission.BRANCH_MANAGE) && (
          <Button icon={<EditOutlined />} onClick={() => setEditingBranch(true)}>{t('org.edit')}</Button>
        )}
      />
      <Descriptions bordered size="small" column={{ xs: 1, md: 2 }} items={[
        { key: 'code', label: t('org.fields.code'), children: b.code },
        { key: 'dda', label: t('org.fields.ddaLicenseNo'), children: b.ddaLicenseNo },
        { key: 'address', label: t('org.fields.address'), children: b.address },
        { key: 'phone', label: t('org.fields.phone'), children: b.phone },
        { key: 'status', label: t('org.fields.status'), children: <StatusTag active={b.active} /> },
      ]} />

      <Card title={t('org.locations')} style={{ marginTop: 24 }}
            extra={canManageLocations && (
              <Button icon={<PlusOutlined />} onClick={() => setCreatingLocation(true)}>{t('org.newLocation')}</Button>
            )}>
        <Table rowKey="id" size="small" columns={columns} dataSource={locations.data}
               loading={locations.isPending} pagination={false} />
      </Card>

      <BranchFormModal open={editingBranch} companyId={companyId} branch={b} onClose={() => setEditingBranch(false)} />
      <LocationFormModal open={creatingLocation} companyId={companyId} branchId={branchId}
                         onClose={() => setCreatingLocation(false)} />
      <LocationFormModal open={!!editingLocation} companyId={companyId} branchId={branchId}
                         location={editingLocation} onClose={() => setEditingLocation(undefined)} />
    </>
  )
}