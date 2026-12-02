import { type QueryClient, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect } from 'react'
import { api, call, onUnauthenticated } from '../api/client'
import { ApiError } from '../api/errors'
import type { components } from '../api/schema'

export type CurrentUser = components['schemas']['CurrentUser']
export type LoginRequest = components['schemas']['LoginRequest']
export type ChangePasswordRequest = components['schemas']['ChangePasswordRequest']

export const ME_KEY = ['auth', 'me'] as const

/** The logged-in user, or null when nobody is logged in. "Logged out" is a normal state, not an error. */
async function fetchMe(): Promise<CurrentUser | null> {
  try {
    return await call(() => api.GET('/api/v1/auth/me'))
  } catch (error) {
    if (error instanceof ApiError && error.code === 'UNAUTHENTICATED') {
      return null
    }
    throw error
  }
}

/** Drop every cached query except "me". Never remove "me": screens are subscribed to it (removing it breaks updates or loops). */
function removeAllExceptMe(queryClient: QueryClient) {
    queryClient.removeQueries({ predicate: (query) => query.queryKey[0] !== ME_KEY[0] })
  }
  
  /** Forget everything about the previous user (shared counter PCs!) and mark the app logged out. */
  export function endSession(queryClient: QueryClient) {
    removeAllExceptMe(queryClient)
    queryClient.setQueryData(ME_KEY, null)
  }

export function useMe() {
  return useQuery({ queryKey: ME_KEY, queryFn: fetchMe })
}

export function useLogin() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: LoginRequest) => call(() => api.POST('/api/v1/auth/login', { body })),
    onSuccess: (user) => {
      removeAllExceptMe(queryClient)         // nothing from a previous user survives a new login
      queryClient.setQueryData(ME_KEY, user)
    },
  })
}

export function useLogout() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => call(() => api.POST('/api/v1/auth/logout')),
    onSettled: () => endSession(queryClient),   // even if the server call failed: forget locally
  })
}

export function useChangePassword() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: ChangePasswordRequest) => call(() => api.POST('/api/v1/auth/password', { body })),
    onSuccess: (user) => queryClient.setQueryData(ME_KEY, user),
  })
}

/** Mount ONCE (AuthEvents): when any call reports UNAUTHENTICATED, drop all cached data. */
export function useSessionEndedListener() {
  const queryClient = useQueryClient()
  useEffect(
    () =>
      onUnauthenticated(() => {
        // Only a session that WAS active can end. While logged out, a 401 is just "not logged in".
        if (queryClient.getQueryData(ME_KEY)) {
          endSession(queryClient)
        }
      }),
    [queryClient],
  )
}