import { type QueryClient, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, call } from '../api/client'
import type { CreateUserRequest, GrantRequest, UpdateProfileRequest } from './types'

export const userKeys = {
  all: ['users'] as const,
  one: (userId: number) => ['users', userId] as const,
}

/** Any user change can affect the list and the detail: refresh both, success or not. */
const refresh = (queryClient: QueryClient) => queryClient.invalidateQueries({ queryKey: userKeys.all })

export function useUsers() {
  return useQuery({ queryKey: userKeys.all, queryFn: () => call(() => api.GET('/api/v1/users')) })
}

export function useUser(userId: number) {
  return useQuery({
    queryKey: userKeys.one(userId),
    queryFn: () => call(() => api.GET('/api/v1/users/{userId}', { params: { path: { userId } } })),
    enabled: Number.isFinite(userId),
  })
}

export function useCreateUser() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: CreateUserRequest) => call(() => api.POST('/api/v1/users', { body })),
    onSettled: () => refresh(queryClient),
  })
}

export function useGrantRole(userId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: GrantRequest) =>
      call(() => api.POST('/api/v1/users/{userId}/grants', { params: { path: { userId } }, body })),
    onSettled: () => refresh(queryClient),
  })
}

export function useRevokeRole(userId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (grantId: number) => call(() => api.POST('/api/v1/users/{userId}/grants/{grantId}/revoke', {
      params: { path: { userId, grantId } },
    })),
    onSettled: () => refresh(queryClient),
  })
}

export function useUpdateProfile(userId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: UpdateProfileRequest) =>
      call(() => api.PUT('/api/v1/users/{userId}', { params: { path: { userId } }, body })),
    onSettled: () => refresh(queryClient),
  })
}

export function useResetPassword(userId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (temporaryPassword: string) => call(() => api.POST('/api/v1/users/{userId}/reset-password', {
      params: { path: { userId } }, body: { temporaryPassword },
    })),
    onSettled: () => refresh(queryClient),
  })
}

export function useUnlockUser(userId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => call(() => api.POST('/api/v1/users/{userId}/unlock', { params: { path: { userId } } })),
    onSettled: () => refresh(queryClient),
  })
}

export function useDeactivateUser(userId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => call(() => api.POST('/api/v1/users/{userId}/deactivate', { params: { path: { userId } } })),
    onSettled: () => refresh(queryClient),
  })
}

export function useActivateUser(userId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: () => call(() => api.POST('/api/v1/users/{userId}/activate', { params: { path: { userId } } })),
    onSettled: () => refresh(queryClient),
  })
}