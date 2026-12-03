import { useQueries } from '@tanstack/react-query'
import { Form, type FormInstance, Select } from 'antd'
import { useTranslation } from 'react-i18next'
import { api, call } from '../api/client'
import { Permission, hasGlobal } from '../auth/permissions'
import { type CurrentUser, useMe } from '../auth/useAuth'
import { orgKeys, useBranches, useCompanies, useLocations } from '../organization/orgApi'
import type { ScopeLevel } from './types'

/** Companies the admin may assign roles in: all for GLOBAL admins, otherwise their own COMPANY-level scopes. */
function useCompanyOptions(me: CurrentUser | null | undefined) {
  const global = hasGlobal(me, Permission.USER_MANAGE)
  const all = useCompanies(global)
  const ownIds = (me?.permissions?.[Permission.USER_MANAGE] ?? [])
    .filter((s) => s.level === 'COMPANY' && s.id != null)
    .map((s) => s.id as number)
  const own = useQueries({
    queries: (global ? [] : ownIds).map((companyId) => ({
      queryKey: orgKeys.company(companyId),
      queryFn: () => call(() => api.GET('/api/v1/companies/{companyId}', { params: { path: { companyId } } })),
    })),
  })
  const companies = global ? (all.data ?? []) : own.flatMap((q) => (q.data ? [q.data] : []))
  return { global, options: companies.map((c) => ({ value: c.id as number, label: `${c.code} · ${c.name}` })) }
}

/** Level, then company, branch, location as needed. Field names: level, companyId, branchId, locationId. */
export function ScopeFields({ form }: { form: FormInstance }) {
  const { t } = useTranslation()
  const { data: me } = useMe()
  const level = Form.useWatch('level', form) as ScopeLevel | undefined
  const companyId = Form.useWatch('companyId', form) as number | undefined
  const branchId = Form.useWatch('branchId', form) as number | undefined
  const { global, options: companyOptions } = useCompanyOptions(me)
  const branches = useBranches(companyId ?? Number.NaN)
  const locations = useLocations(companyId ?? Number.NaN, branchId ?? Number.NaN)
  const required = { required: true, message: t('org.validation.required') }
  const levels: ScopeLevel[] = global ? ['GLOBAL', 'COMPANY', 'BRANCH', 'LOCATION'] : ['COMPANY', 'BRANCH', 'LOCATION']

  return (
    <>
      <Form.Item name="level" label={t('users.scope.level')} rules={[required]}>
        <Select
          options={levels.map((value) => ({ value, label: t(`users.scope.levels.${value}`) }))}
          onChange={() => form.setFieldsValue({ companyId: undefined, branchId: undefined, locationId: undefined })}
        />
      </Form.Item>
      {level && level !== 'GLOBAL' && (
        <Form.Item name="companyId" label={t('users.scope.company')} rules={[required]}>
          <Select showSearch optionFilterProp="label" options={companyOptions}
                  onChange={() => form.setFieldsValue({ branchId: undefined, locationId: undefined })} />
        </Form.Item>
      )}
      {(level === 'BRANCH' || level === 'LOCATION') && (
        <Form.Item name="branchId" label={t('users.scope.branch')} rules={[required]}>
          <Select showSearch optionFilterProp="label" loading={branches.isFetching}
                  options={(branches.data ?? []).map((b) => ({ value: b.id as number, label: `${b.code} · ${b.name}` }))}
                  onChange={() => form.setFieldsValue({ locationId: undefined })} />
        </Form.Item>
      )}
      {level === 'LOCATION' && (
        <Form.Item name="locationId" label={t('users.scope.location')} rules={[required]}>
          <Select showSearch optionFilterProp="label" loading={locations.isFetching}
                  options={(locations.data ?? []).map((l) => ({ value: l.id as number, label: `${l.code} · ${l.name}` }))} />
        </Form.Item>
      )}
    </>
  )
}