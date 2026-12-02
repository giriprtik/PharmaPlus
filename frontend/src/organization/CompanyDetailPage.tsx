import { EditOutlined, PlusOutlined } from '@ant-design/icons'
import { Button, Card, Descriptions, Result, Spin, Table, type TableColumnsType } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link, useParams } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { Permission, can } from '../auth/permissions'
import { useMe } from '../auth/useAuth'
import { PageTitle } from '../components/PageTitle'
import { StatusTag } from '../components/StatusTag'
import { BranchFormModal } from './BranchFormModal'
import { CompanyFormModal } from './CompanyFormModal'
import { useBranches, useCompany } from './orgApi'
import type { Branch } from './types'

/** Temporary date formatting; a shared AD/BS formatter comes with the platform step. */
const when = (iso?: string) => (iso ? new Date(iso).toLocaleString() : '')

export function CompanyDetailPage() {
  const { t } = useTranslation()
  const companyId = Number(useParams().companyId)
  const { data: me } = useMe()
  const company = useCompany(companyId)
  const branches = useBranches(companyId)
  const [editing, setEditing] = useState(false)
  const [creatingBranch, setCreatingBranch] = useState(false)

  if (company.isPending) return <Spin />
  if (company.isError || !company.data) return <Result status="warning" title={t(errorMessageKey(company.error))} />
  const c = company.data

  const columns: TableColumnsType<Branch> = [
    { title: t('org.fields.code'), dataIndex: 'code',
      render: (code: string, b) => <Link to={`/companies/${companyId}/branches/${b.id}`}>{code}</Link> },
    { title: t('org.fields.name'), dataIndex: 'name' },
    { title: t('org.fields.status'), dataIndex: 'active', render: (active: boolean) => <StatusTag active={active} /> },
  ]

  return (
    <>
      <PageTitle
        breadcrumb={[{ title: <Link to="/companies">{t('org.companies')}</Link> }, { title: c.name }]}
        title={c.name}
        extra={can(me, Permission.COMPANY_MANAGE) && (
          <Button icon={<EditOutlined />} onClick={() => setEditing(true)}>{t('org.edit')}</Button>
        )}
      />
      <Descriptions bordered size="small" column={{ xs: 1, md: 2 }} items={[
        { key: 'code', label: t('org.fields.code'), children: c.code },
        { key: 'pan', label: t('org.fields.panVatNo'), children: c.panVatNo },
        { key: 'legal', label: t('org.fields.legalName'), children: c.legalName },
        { key: 'dda', label: t('org.fields.ddaLicenseNo'), children: c.ddaLicenseNo },
        { key: 'address', label: t('org.fields.address'), children: c.address },
        { key: 'phone', label: t('org.fields.phone'), children: c.phone },
        { key: 'email', label: t('org.fields.email'), children: c.email },
        { key: 'status', label: t('org.fields.status'), children: <StatusTag active={c.active} /> },
        { key: 'updated', label: t('org.fields.updated'), children: `${when(c.updatedAt)} · ${c.updatedBy ?? ''}` },
      ]} />

      <Card title={t('org.branches')} style={{ marginTop: 24 }}
            extra={can(me, Permission.BRANCH_MANAGE) && (
              <Button icon={<PlusOutlined />} onClick={() => setCreatingBranch(true)}>{t('org.newBranch')}</Button>
            )}>
        <Table rowKey="id" size="small" columns={columns} dataSource={branches.data}
               loading={branches.isPending} pagination={false} />
      </Card>

      <CompanyFormModal open={editing} company={c} onClose={() => setEditing(false)} />
      <BranchFormModal open={creatingBranch} companyId={companyId} onClose={() => setCreatingBranch(false)} />
    </>
  )
}