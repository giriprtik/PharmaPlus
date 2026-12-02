import { PlusOutlined } from '@ant-design/icons'
import { Alert, Button, Result, Table, type TableColumnsType } from 'antd'
import { useState } from 'react'
import { useTranslation } from 'react-i18next'
import { Link } from 'react-router'
import { errorMessageKey } from '../api/errorMessage'
import { ApiError } from '../api/errors'
import { Permission, hasGlobal } from '../auth/permissions'
import { useMe } from '../auth/useAuth'
import { PageTitle } from '../components/PageTitle'
import { StatusTag } from '../components/StatusTag'
import { CompanyFormModal } from './CompanyFormModal'
import { useCompanies } from './orgApi'
import type { Company } from './types'

const byText = (key: keyof Company) => (a: Company, b: Company) =>
  String(a[key] ?? '').localeCompare(String(b[key] ?? ''))

export function CompaniesPage() {
  const { t } = useTranslation()
  const { data: me } = useMe()
  const companies = useCompanies()
  const [creating, setCreating] = useState(false)

  // Listing ALL companies is GLOBAL-only (F58 brings scope-filtered lists).
  if (companies.error instanceof ApiError && companies.error.code === 'ACCESS_DENIED') {
    return <Result status="info" title={t('org.limitedAccess')} />
  }

  const columns: TableColumnsType<Company> = [
    { title: t('org.fields.code'), dataIndex: 'code', sorter: byText('code'), defaultSortOrder: 'ascend',
      render: (code: string, company) => <Link to={`/companies/${company.id}`}>{code}</Link> },
    { title: t('org.fields.name'), dataIndex: 'name', sorter: byText('name') },
    { title: t('org.fields.panVatNo'), dataIndex: 'panVatNo' },
    { title: t('org.fields.status'), dataIndex: 'active', render: (active: boolean) => <StatusTag active={active} /> },
  ]

  return (
    <>
      <PageTitle
        title={t('org.companies')}
        extra={hasGlobal(me, Permission.COMPANY_MANAGE) && (
          <Button type="primary" icon={<PlusOutlined />} onClick={() => setCreating(true)}>{t('org.newCompany')}</Button>
        )}
      />
      {companies.isError && (
        <Alert type="error" showIcon title={t(errorMessageKey(companies.error))} style={{ marginBottom: 16 }} />
      )}
      <Table rowKey="id" columns={columns} dataSource={companies.data} loading={companies.isPending}
             pagination={{ pageSize: 20, hideOnSinglePage: true }} />
      <CompanyFormModal open={creating} onClose={() => setCreating(false)} />
    </>
  )
}