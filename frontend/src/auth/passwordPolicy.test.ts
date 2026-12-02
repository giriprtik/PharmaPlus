import { describe, expect, it } from 'vitest'
import { ApiError } from '../api/errors'
import { policyFailure } from './passwordPolicy'

describe('policyFailure', () => {
  it('reads the broken rules and limits, ignoring unknown codes', () => {
    const error = new ApiError({
      status: 422, code: 'PASSWORD_POLICY_VIOLATION',
      violations: ['TOO_SHORT', 'SOMETHING_NEW'], minLength: 10, maxBytes: 72,
    })

    expect(policyFailure(error)).toEqual({ rules: ['TOO_SHORT'], minLength: 10, maxBytes: 72 })
  })

  it('is null for any other error', () => {
    expect(policyFailure(new ApiError({ status: 422, code: 'CURRENT_PASSWORD_INCORRECT' }))).toBeNull()
    expect(policyFailure(new Error('boom'))).toBeNull()
  })
})