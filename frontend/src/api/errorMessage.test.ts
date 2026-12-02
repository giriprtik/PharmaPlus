import { describe, expect, it } from 'vitest'
import { errorMessageKey } from './errorMessage'
import { ApiError } from './errors'

describe('errorMessageKey', () => {
  it('maps known codes to their message', () => {
    expect(errorMessageKey(new ApiError({ status: 401, code: 'INVALID_CREDENTIALS' }))).toBe('errors.invalidCredentials')
    expect(errorMessageKey(new ApiError({ status: 0, code: 'NETWORK_ERROR' }))).toBe('errors.network')
  })

  it('falls back to a generic message for anything else', () => {
    expect(errorMessageKey(new ApiError({ status: 500, code: 'INTERNAL_ERROR' }))).toBe('errors.unexpected')
    expect(errorMessageKey(new Error('boom'))).toBe('errors.unexpected')
  })
})