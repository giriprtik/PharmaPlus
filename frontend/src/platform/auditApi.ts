import { useInfiniteQuery } from '@tanstack/react-query'
import { api, call } from '../api/client'
import type { components, paths } from '../api/schema'

type AuditQuery = NonNullable<paths['/api/v1/audit']['get']['parameters']['query']>
export type AuditActionName = NonNullable<AuditQuery['action']>
export type AuditEntry = components['schemas']['AuditEntryView']

/** Every action the API accepts, in the order the filter shows them. `satisfies` breaks the build if the API drops one. */
export const AUDIT_ACTIONS = [
  'LOGIN_SUCCEEDED', 'LOGIN_FAILED', 'ACCOUNT_LOCKED', 'LOGOUT', 'PASSWORD_CHANGED',
  'USER_CREATED', 'USER_PROFILE_UPDATED', 'USER_PASSWORD_RESET', 'USER_UNLOCKED', 'USER_DEACTIVATED', 'USER_ACTIVATED',
  'ROLE_GRANTED', 'ROLE_REVOKED',
  'OVERRIDE_APPROVED', 'OVERRIDE_REJECTED', 'OVERRIDE_USED',
  'COMPANY_CREATED', 'COMPANY_UPDATED', 'BRANCH_CREATED', 'BRANCH_UPDATED', 'LOCATION_CREATED', 'LOCATION_UPDATED',
  'SETTING_CHANGED', 'SETTING_RESET', 'CALENDAR_YEAR_CONFIRMED', 'DOC_SERIES_CREATED', 'DOC_SERIES_UPDATED',
] as const satisfies readonly AuditActionName[]

export const AUDIT_ENTITIES = [
  'AppUser', 'Company', 'Branch', 'Location', 'Setting', 'OverrideApproval', 'BsCalendarYear', 'DocSeries',
] as const
export type AuditEntityType = (typeof AUDIT_ENTITIES)[number]

export interface AuditFilters {
  from?: string            // ISO instant, inclusive
  to?: string              // ISO instant, exclusive
  action?: AuditActionName
  actorId?: number
  entityType?: string
  entityId?: string
}

export const PAGE_SIZE = 50

export function useAuditLog(filters: AuditFilters) {
  return useInfiniteQuery({
    queryKey: ['audit', filters],
    queryFn: ({ pageParam }) => call(() => api.GET('/api/v1/audit', {
      params: { query: { ...filters, page: pageParam, size: PAGE_SIZE } },
    })),
    initialPageParam: 0,
    getNextPageParam: (last) => (last.hasMore ? (last.page ?? 0) + 1 : undefined),
  })
}