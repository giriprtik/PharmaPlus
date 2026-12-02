import { ApiError } from './errors'

/** Translation keys for error codes. Screens may add their own on top. */
export type ErrorMessageKey =
  | 'errors.invalidCredentials'
  | 'errors.network'
  | 'errors.accessDenied'
  | 'errors.sessionExpired'
  | 'errors.unexpected'
  | 'errors.notFound'
  | 'errors.validation'
  | 'errors.duplicateCode'
  | 'errors.duplicatePan'
  | 'errors.parentInactive'
  | 'errors.hasActiveChildren'
  | 'errors.saleNotAllowed'
  | 'errors.concurrentModification'

const BY_CODE: Record<string, ErrorMessageKey> = {
  INVALID_CREDENTIALS: 'errors.invalidCredentials',
  NETWORK_ERROR: 'errors.network',
  ACCESS_DENIED: 'errors.accessDenied',
  UNAUTHENTICATED: 'errors.sessionExpired',
  NOT_FOUND: 'errors.notFound',
  VALIDATION_FAILED: 'errors.validation',
  DUPLICATE_CODE: 'errors.duplicateCode',
  DUPLICATE_PAN: 'errors.duplicatePan',
  PARENT_INACTIVE: 'errors.parentInactive',
  HAS_ACTIVE_CHILDREN: 'errors.hasActiveChildren',
  SALE_NOT_ALLOWED: 'errors.saleNotAllowed',
  CONCURRENT_MODIFICATION: 'errors.concurrentModification',
}

/** Which message to show for an error: by our stable code, never by the server's English text. */
export function errorMessageKey(error: unknown): ErrorMessageKey {
  return (error instanceof ApiError && BY_CODE[error.code]) || 'errors.unexpected'
}