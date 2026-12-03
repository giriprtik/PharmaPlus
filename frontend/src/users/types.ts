import type { components } from '../api/schema'

type Schemas = components['schemas']

export type UserSummary = Schemas['UserSummary']
export type UserDetail = Schemas['UserDetail']
export type GrantView = Schemas['GrantView']
export type CreateUserRequest = Schemas['CreateUserRequest']
export type GrantRequest = Schemas['GrantRequest']
export type UpdateProfileRequest = Schemas['UpdateProfileRequest']
export type AccessScope = Schemas['AccessScope']
export type ScopeLevel = NonNullable<AccessScope['level']>

/** Seeded roles (V004, V006). Labels: users.roles.<CODE>. */
export const ROLE_CODES = ['STAFF', 'CASHIER', 'BRANCH_MANAGER', 'OWNER', 'SYSTEM_ADMIN'] as const
export type RoleCode = (typeof ROLE_CODES)[number]

export function isRoleCode(value: unknown): value is RoleCode {
  return typeof value === 'string' && (ROLE_CODES as readonly string[]).includes(value)
}

/** Form fields for picking a scope → the API's AccessScope. */
export interface ScopeValues {
  level?: ScopeLevel
  companyId?: number
  branchId?: number
  locationId?: number
}

export function scopeFromValues(values: ScopeValues): AccessScope {
  switch (values.level) {
    case 'COMPANY': return { level: 'COMPANY', id: values.companyId }
    case 'BRANCH': return { level: 'BRANCH', id: values.branchId }
    case 'LOCATION': return { level: 'LOCATION', id: values.locationId }
    default: return { level: 'GLOBAL' }
  }
}