import { ApiError } from './errors'

/** Translation keys for error codes the user can meet anywhere. Screens add their own on top. */
export type ErrorMessageKey =
  | 'errors.invalidCredentials'
  | 'errors.network'
  | 'errors.accessDenied'
  | 'errors.sessionExpired'
  | 'errors.unexpected'

const BY_CODE: Record<string, ErrorMessageKey> = {
  INVALID_CREDENTIALS: 'errors.invalidCredentials',
  NETWORK_ERROR: 'errors.network',
  ACCESS_DENIED: 'errors.accessDenied',
  UNAUTHENTICATED: 'errors.sessionExpired',
}

/** Which message to show for an error: by our stable code, never by the server's English text. */
export function errorMessageKey(error: unknown): ErrorMessageKey {
  return (error instanceof ApiError && BY_CODE[error.code]) || 'errors.unexpected'
}