import { describe, expect, it } from 'vitest'
import { Permission, can } from './permissions'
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
})