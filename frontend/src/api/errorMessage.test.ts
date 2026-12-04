import { describe, expect, it } from 'vitest'
import { ApiError, type Problem } from './errors'
import i18n from '../i18n'          // ← however your other tests load i18n; copy that import
import { errorMessageKey } from './errorMessage'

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

describe('error messages', () => {
    it('every mapped error code has an English text', () => {
      const codes = ['DUPLICATE_NAME', 'INVALID_CODE', 'CATALOG_ENTRY_NOT_FOUND', 'REFERENCE_NOT_FOUND',
        'CATEGORY_TREE_INVALID', 'CUSTOM_FIELD_DEFINITION_INVALID', 'PRODUCT_RULES_VIOLATED',
        'DUPLICATE_PRODUCT_CODE', 'DUPLICATE_BARCODE', 'BARCODE_NOT_FOUND', 'UNKNOWN_SETTING']
      for (const code of codes) {
        const key = errorMessageKey(new ApiError({ code, status: 422 } as Problem))
        expect(key, code).not.toBe('errors.unexpected')
        expect(i18n.exists(key), key).toBe(true)
      }
    })
  })