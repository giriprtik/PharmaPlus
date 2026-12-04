import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, call } from '../api/client'
import { platformKeys } from './platformApi'

export const settingsKeys = {
  all: ['settings'] as const,
  list: ['settings', 'list'] as const,
}

export function useSettings() {
  return useQuery({ queryKey: settingsKeys.list, queryFn: () => call(() => api.GET('/api/v1/settings')) })
}

/** After any change: the admin list, the client values (idle timeout, POS limits) and the calendar banner may differ. */
function useRefreshAfterChange() {
  const queryClient = useQueryClient()
  return () => Promise.all([
    queryClient.invalidateQueries({ queryKey: settingsKeys.all }),
    queryClient.invalidateQueries({ queryKey: platformKeys.readiness }),
  ])
}

export function useUpdateSetting() {
  const refresh = useRefreshAfterChange()
  return useMutation({
    mutationFn: ({ key, value, version }: { key: string; value: string; version?: number }) =>
      call(() => api.PUT('/api/v1/settings/{key}', { params: { path: { key } }, body: { value, version } })),
    onSettled: refresh,
  })
}

export function useResetSetting() {
  const refresh = useRefreshAfterChange()
  return useMutation({
    mutationFn: ({ key, version }: { key: string; version?: number }) =>
      call(() => api.POST('/api/v1/settings/{key}/reset', { params: { path: { key } }, body: { version } })),
    onSettled: refresh,
  })
}