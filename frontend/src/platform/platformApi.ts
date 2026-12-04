import { useQuery } from '@tanstack/react-query'
import { api, call } from '../api/client'
import { Permission, hasGlobal } from '../auth/permissions'
import { useMe } from '../auth/useAuth'

export const platformKeys = {
  today: ['calendar', 'today'] as const,
  readiness: ['calendar', 'readiness'] as const,
  clientSettings: ['settings', 'client'] as const,
}

// No refetchInterval anywhere here: background polling would keep the session alive forever (F53).

/** Today in Nepal (BS + AD + fiscal year). Any signed-in user. */
export function useCalendarToday() {
  const { data: me } = useMe()
  return useQuery({
    queryKey: platformKeys.today,
    queryFn: () => call(() => api.GET('/api/v1/calendar/today')),
    enabled: !!me && !me.mustChangePassword,
    staleTime: 10 * 60_000,
  })
}

/** Calendar readiness for the admin banner. Only fetched for GLOBAL settings admins. */
export function useCalendarReadiness() {
  const { data: me } = useMe()
  return useQuery({
    queryKey: platformKeys.readiness,
    queryFn: () => call(() => api.GET('/api/v1/calendar/readiness')),
    enabled: hasGlobal(me, Permission.SETTINGS_MANAGE) && !me?.mustChangePassword,
    staleTime: 30 * 60_000,
  })
}

/** Client-visible settings (idle timeout, POS limits). Any signed-in user. */
export function useClientSettings() {
  const { data: me } = useMe()
  return useQuery({
    queryKey: platformKeys.clientSettings,
    queryFn: () => call(() => api.GET('/api/v1/settings/client')),
    enabled: !!me && !me.mustChangePassword,
    staleTime: 5 * 60_000,
  })
}