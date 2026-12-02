import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { act, renderHook, waitFor } from '@testing-library/react'
import type { ReactNode } from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { api, call } from '../api/client'
import { ME_KEY, useLogin, useLogout, useMe, useSessionEndedListener } from './useAuth'

const fetchMock = vi.fn()
const RAM = { userId: 1, username: 'ram', displayName: 'Ram', mustChangePassword: false, permissions: {} }

function json(status: number, body: unknown) {
  return new Response(JSON.stringify(body), { status, headers: { 'Content-Type': 'application/json' } })
}

function setup() {
  const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  const wrapper = ({ children }: { children: ReactNode }) => (
    <QueryClientProvider client={queryClient}>{children}</QueryClientProvider>
  )
  return { queryClient, wrapper }
}

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  document.cookie = 'XSRF-TOKEN=token-1; path=/'
})

afterEach(() => {
  vi.unstubAllGlobals()
  document.cookie = 'XSRF-TOKEN=; path=/; expires=Thu, 01 Jan 1970 00:00:00 GMT'
})

describe('auth state', () => {
  it('useMe is null when nobody is logged in', async () => {
    fetchMock.mockResolvedValueOnce(json(401, { status: 401, code: 'UNAUTHENTICATED' }))
    const { wrapper } = setup()

    const { result } = renderHook(() => useMe(), { wrapper })

    await waitFor(() => expect(result.current.isSuccess).toBe(true))
    expect(result.current.data).toBeNull()
  })

  it('useMe returns the logged-in user', async () => {
    fetchMock.mockResolvedValueOnce(json(200, RAM))
    const { wrapper } = setup()

    const { result } = renderHook(() => useMe(), { wrapper })

    await waitFor(() => expect(result.current.data).toMatchObject({ username: 'ram' }))
  })

  it('login stores the user and drops anything cached before', async () => {
    fetchMock.mockResolvedValueOnce(json(200, RAM))
    const { queryClient, wrapper } = setup()
    queryClient.setQueryData(['companies'], [{ id: 7 }])        // left over from a previous user

    const { result } = renderHook(() => useLogin(), { wrapper })
    await act(() => result.current.mutateAsync({ username: 'ram', password: 'Correct-Horse-1' }))

    expect(queryClient.getQueryData(ME_KEY)).toMatchObject({ username: 'ram' })
    expect(queryClient.getQueryData(['companies'])).toBeUndefined()
  })

  it('logout forgets everything locally even if the server call fails', async () => {
    fetchMock.mockResolvedValueOnce(json(500, { status: 500, code: 'INTERNAL_ERROR' }))
    const { queryClient, wrapper } = setup()
    queryClient.setQueryData(ME_KEY, RAM)
    queryClient.setQueryData(['companies'], [{ id: 7 }])

    const { result } = renderHook(() => useLogout(), { wrapper })
    await act(async () => {
      await result.current.mutateAsync().catch(() => undefined)
    })

    expect(queryClient.getQueryData(ME_KEY)).toBeNull()
    expect(queryClient.getQueryData(['companies'])).toBeUndefined()
  })

  it('a session ending anywhere clears all cached data', async () => {
    fetchMock.mockResolvedValueOnce(json(401, { status: 401, code: 'UNAUTHENTICATED' }))
    const { queryClient, wrapper } = setup()
    queryClient.setQueryData(ME_KEY, RAM)
    queryClient.setQueryData(['companies'], [{ id: 7 }])
    renderHook(() => useSessionEndedListener(), { wrapper })

    await call(() => api.GET('/api/v1/companies')).catch(() => undefined)

    expect(queryClient.getQueryData(ME_KEY)).toBeNull()
    expect(queryClient.getQueryData(['companies'])).toBeUndefined()
  })

  it('a logged-out start asks the server once, not in a loop', async () => {
    fetchMock.mockImplementation(async () => json(401, { status: 401, code: 'UNAUTHENTICATED' }))
    const { wrapper } = setup()

    const { result } = renderHook(() => {
      useSessionEndedListener()
      return useMe()
    }, { wrapper })

    await waitFor(() => expect(result.current.isSuccess).toBe(true))
    await new Promise((resolve) => setTimeout(resolve, 100))     // give a loop the chance to show itself
    expect(result.current.data).toBeNull()
    expect(fetchMock).toHaveBeenCalledTimes(1)
  })

  it('a screen watching useMe updates right after login (no refresh needed)', async () => {
    fetchMock
      .mockResolvedValueOnce(json(401, { status: 401, code: 'UNAUTHENTICATED' }))   // initial GET /me
      .mockResolvedValueOnce(json(200, RAM))                                          // POST /login
    const { wrapper } = setup()

    const { result } = renderHook(() => ({ me: useMe(), login: useLogin() }), { wrapper })
    await waitFor(() => expect(result.current.me.data).toBeNull())

    await act(() => result.current.login.mutateAsync({ username: 'ram', password: 'Correct-Horse-1' }))

    await waitFor(() => expect(result.current.me.data).toMatchObject({ username: 'ram' }))
  })
})