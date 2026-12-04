import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, call } from '../api/client'
import type { components } from '../api/schema'
import { platformKeys } from './platformApi'

export type YearView = components['schemas']['YearView']
export type DateView = components['schemas']['DateView']

export const calendarKeys = { years: ['calendar', 'years'] as const }

export function useCalendarYears() {
  return useQuery({ queryKey: calendarKeys.years, queryFn: () => call(() => api.GET('/api/v1/calendar/years')) })
}

/** Confirming changes the years list, the banner and today's status. */
export function useConfirmYear() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ year, version }: { year: number; version?: number }) =>
      call(() => api.POST('/api/v1/calendar/years/{year}/confirm', { params: { path: { year } }, body: { version } })),
    onSettled: () => Promise.all([
      queryClient.invalidateQueries({ queryKey: calendarKeys.years }),
      queryClient.invalidateQueries({ queryKey: platformKeys.readiness }),
      queryClient.invalidateQueries({ queryKey: platformKeys.today }),
    ]),
  })
}

export function convertToBs(date: string) {
  return call(() => api.GET('/api/v1/calendar/to-bs', { params: { query: { date } } }))
}

export function convertToAd(date: string) {
  return call(() => api.GET('/api/v1/calendar/to-ad', { params: { query: { date } } }))
}