import { describe, expect, it } from 'vitest'
import { Permission, can, hasGlobal } from './permissions'
import type { CurrentUser } from './useAuth'

const user = {
  userId: 1,
  username: 'ram',
  displayName: 'Ram',
  mustChangePassword: false,
  permissions: { 'organization.read': [{ level: 'COMPANY', id: 7 }] },
} as unknown as CurrentUser

describe('can', () => {
  it('is true when the permission is held at any scope', () => {
    expect(can(user, Permission.ORGANIZATION_READ)).toBe(true)
  })

  it('is false when the permission is not held', () => {
    expect(can(user, Permission.COMPANY_MANAGE)).toBe(false)
  })

  it('is false when nobody is logged in', () => {
    expect(can(null, Permission.ORGANIZATION_READ)).toBe(false)
  })

  it('hasGlobal needs a GLOBAL scope', () => {
    expect(hasGlobal(user, Permission.ORGANIZATION_READ)).toBe(false)     // held, but only for COMPANY 7
    const admin = { ...user, permissions: { 'organization.read': [{ level: 'GLOBAL' }] } } as unknown as CurrentUser
    expect(hasGlobal(admin, Permission.ORGANIZATION_READ)).toBe(true)
  })
})