import { describe, expect, it } from 'vitest'
import { generateTemporaryPassword } from './tempPassword'

describe('generateTemporaryPassword', () => {
  it('is long enough for the policy and has no look-alike characters', () => {
    const password = generateTemporaryPassword()
    expect(password.length).toBeGreaterThanOrEqual(16)
    expect(password).not.toMatch(/[0O1lI]/)
  })

  it('is different every time', () => {
    expect(new Set(Array.from({ length: 50 }, generateTemporaryPassword)).size).toBe(50)
  })
})