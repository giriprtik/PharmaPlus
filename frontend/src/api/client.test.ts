import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api, call, onUnauthenticated } from './client'
import { ApiError } from './errors'

const fetchMock = vi.fn()

function json(status: number, body: unknown): Response {
  return new Response(JSON.stringify(body), {
    status,
    headers: { 'Content-Type': status < 400 ? 'application/json' : 'application/problem+json' },
  })
}

function setCsrfCookie(value: string) {
  document.cookie = `XSRF-TOKEN=${value}; path=/`
}

function clearCsrfCookie() {
  document.cookie = 'XSRF-TOKEN=; path=/; expires=Thu, 01 Jan 1970 00:00:00 GMT'
}

function urlOf(input: unknown): string {
  return typeof input === 'string' ? input : (input as Request).url
}

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie('token-1')
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

describe('API client', () => {
  it('returns data from a successful GET, without a CSRF header', async () => {
    fetchMock.mockResolvedValueOnce(json(200, { username: 'ram' }))

    const me = await call(() => api.GET('/api/v1/auth/me'))

    expect(me).toMatchObject({ username: 'ram' })
    expect((fetchMock.mock.calls[0][0] as Request).headers.get('X-XSRF-TOKEN')).toBeNull()
  })

  it('sends the CSRF cookie value as a header on writes', async () => {
    fetchMock.mockResolvedValueOnce(new Response(null, { status: 204 }))

    await call(() => api.POST('/api/v1/auth/logout'))

    expect((fetchMock.mock.calls[0][0] as Request).headers.get('X-XSRF-TOKEN')).toBe('token-1')
  })

  it('fetches a CSRF token first when there is none', async () => {
    clearCsrfCookie()
    fetchMock.mockImplementation(async (input: unknown) => {
      if (urlOf(input).endsWith('/api/v1/auth/csrf')) {
        setCsrfCookie('fresh-token')
        return new Response(null, { status: 204 })
      }
      return new Response(null, { status: 204 })
    })

    await call(() => api.POST('/api/v1/auth/logout'))

    const write = fetchMock.mock.calls.find((c) => urlOf(c[0]).endsWith('/logout'))![0] as Request
    expect(write.headers.get('X-XSRF-TOKEN')).toBe('fresh-token')
  })

  it('turns problem JSON into an ApiError with our code', async () => {
    fetchMock.mockResolvedValueOnce(json(403, { status: 403, code: 'ACCESS_DENIED', detail: 'No.' }))

    const failure = call(() => api.GET('/api/v1/companies'))

    await expect(failure).rejects.toBeInstanceOf(ApiError)
    await expect(failure).rejects.toMatchObject({ status: 403, code: 'ACCESS_DENIED' })
  })

  it('retries once with a fresh token after CSRF_TOKEN_INVALID', async () => {
    fetchMock
      .mockResolvedValueOnce(json(403, { status: 403, code: 'CSRF_TOKEN_INVALID' }))   // first attempt
      .mockImplementationOnce(async () => {                                              // GET /csrf
        setCsrfCookie('token-2')
        return new Response(null, { status: 204 })
      })
      .mockResolvedValueOnce(new Response(null, { status: 204 }))                       // retry

    await call(() => api.POST('/api/v1/auth/logout'))

    expect(fetchMock).toHaveBeenCalledTimes(3)
    expect((fetchMock.mock.calls[2][0] as Request).headers.get('X-XSRF-TOKEN')).toBe('token-2')
  })

  it('notifies on UNAUTHENTICATED but not on a wrong password', async () => {
    const listener = vi.fn()
    const unsubscribe = onUnauthenticated(listener)
    fetchMock
      .mockResolvedValueOnce(json(401, { status: 401, code: 'INVALID_CREDENTIALS' }))
      .mockResolvedValueOnce(json(401, { status: 401, code: 'UNAUTHENTICATED' }))

    await expect(call(() => api.POST('/api/v1/auth/login', { body: { username: 'x', password: 'y' } })))
      .rejects.toMatchObject({ code: 'INVALID_CREDENTIALS' })
    expect(listener).not.toHaveBeenCalled()

    await expect(call(() => api.GET('/api/v1/auth/me'))).rejects.toMatchObject({ code: 'UNAUTHENTICATED' })
    expect(listener).toHaveBeenCalledOnce()
    unsubscribe()
  })

  it('reports a network failure as NETWORK_ERROR', async () => {
    fetchMock.mockRejectedValueOnce(new TypeError('Failed to fetch'))

    await expect(call(() => api.GET('/api/v1/auth/me'))).rejects.toMatchObject({ status: 0, code: 'NETWORK_ERROR' })
  })
})