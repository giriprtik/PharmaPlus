import { useQueries } from '@tanstack/react-query'
import { api, call } from '../api/client'
import { type PermissionCode, hasGlobal } from '../auth/permissions'
import { useMe } from '../auth/useAuth'
import { orgKeys, useCompanies } from './orgApi'

/**
 * Companies the signed-in user may act on for one permission: all of them with a GLOBAL grant,
 * otherwise the companies of their COMPANY-level grants (fetched one by one).
 */
export function useCompaniesFor(permission: PermissionCode) {
  const { data: me } = useMe()
  const global = hasGlobal(me, permission)
  const all = useCompanies(global)
  const ownIds = (me?.permissions?.[permission] ?? [])
    .filter((s) => s.level === 'COMPANY' && s.id != null)
    .map((s) => s.id as number)
  const own = useQueries({
    queries: (global ? [] : ownIds).map((companyId) => ({
      queryKey: orgKeys.company(companyId),
      queryFn: () => call(() => api.GET('/api/v1/companies/{companyId}', { params: { path: { companyId } } })),
    })),
  })
  return {
    global,
    companies: global ? (all.data ?? []) : own.flatMap((q) => (q.data ? [q.data] : [])),
    isPending: global ? all.isPending : own.some((q) => q.isPending),
  }
}