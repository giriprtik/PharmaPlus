import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, call } from '../api/client'
import type { components } from '../api/schema'

export type SeriesView = components['schemas']['SeriesView']
type CreateSeriesRequest = components['schemas']['CreateSeriesRequest']
type UpdateSeriesRequest = components['schemas']['UpdateSeriesRequest']

const seriesKey = (companyId: number) => ['numbering', companyId] as const

export function useSeries(companyId: number | undefined) {
  return useQuery({
    queryKey: seriesKey(companyId ?? 0),
    queryFn: () => call(() => api.GET('/api/v1/numbering/companies/{companyId}/series', {
      params: { path: { companyId: companyId as number } },
    })),
    enabled: companyId != null,
  })
}

export function useCreateSeries(companyId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: CreateSeriesRequest) => call(() => api.POST('/api/v1/numbering/companies/{companyId}/series', {
      params: { path: { companyId } }, body,
    })),
    onSettled: () => queryClient.invalidateQueries({ queryKey: seriesKey(companyId) }),
  })
}

export function useUpdateSeries(companyId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: ({ seriesId, body }: { seriesId: number; body: UpdateSeriesRequest }) =>
      call(() => api.PUT('/api/v1/numbering/companies/{companyId}/series/{seriesId}', {
        params: { path: { companyId, seriesId } }, body,
      })),
    onSettled: () => queryClient.invalidateQueries({ queryKey: seriesKey(companyId) }),
  })
}