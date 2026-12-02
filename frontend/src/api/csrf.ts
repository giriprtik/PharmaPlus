import { ApiError } from './errors'

const COOKIE = 'XSRF-TOKEN'

/** The token lives only in the cookie the backend set; we never store it anywhere else. */
export function readCsrfToken(): string | undefined {
  const entry = document.cookie.split('; ').find((c) => c.startsWith(`${COOKIE}=`))
  const value = entry?.slice(COOKIE.length + 1)
  return value ? decodeURIComponent(value) : undefined
}

/** Asks the backend for a fresh token (it arrives as a cookie), then reads it. */
export async function refreshCsrfToken(): Promise<string> {
  await fetch('/api/v1/auth/csrf', { credentials: 'same-origin', signal: AbortSignal.timeout(15_000) })
  const token = readCsrfToken()
  if (!token) {
    throw new ApiError({ status: 0, code: 'CSRF_UNAVAILABLE', detail: 'Could not obtain a security token.' })
  }
  return token
}

export async function ensureCsrfToken(): Promise<string> {
  return readCsrfToken() ?? refreshCsrfToken()
}