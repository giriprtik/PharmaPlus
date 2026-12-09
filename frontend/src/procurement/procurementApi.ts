import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, call } from '../api/client'
import type { components } from '../api/schema'

type S = components['schemas']
export type SupplierView = S['SupplierView']
export type CreateSupplierRequest = S['CreateSupplierRequest']
export type UpdateSupplierRequest = S['UpdateSupplierRequest']

export const PAGE_SIZE = 20

export const procurementKeys = {
  all: ['procurement'] as const,
  suppliers: (q: string, active: boolean | undefined, page: number) => ['procurement', 'suppliers', q, active, page] as const,
}

export function useSuppliers(q: string, active: boolean | undefined, page: number) {
  return useQuery({
    queryKey: procurementKeys.suppliers(q, active, page),
    queryFn: () => call(() => api.GET('/api/v1/procurement/suppliers', {
      params: { query: { q: q || undefined, active, page, size: PAGE_SIZE } } })),
    placeholderData: keepPreviousData,
  })
}

/** Any supplier change refreshes every procurement list (they show supplier names). */
function useProcurementMutation<V, R>(mutationFn: (v: V) => Promise<R>) {
  const queryClient = useQueryClient()
  return useMutation({ mutationFn, onSuccess: () => queryClient.invalidateQueries({ queryKey: procurementKeys.all }) })
}

const byId = (id: number) => ({ params: { path: { id } } })

export const useCreateSupplier = () => useProcurementMutation((body: CreateSupplierRequest) =>
  call(() => api.POST('/api/v1/procurement/suppliers', { body })))
export const useUpdateSupplier = () => useProcurementMutation(({ id, body }: { id: number; body: UpdateSupplierRequest }) =>
  call(() => api.PUT('/api/v1/procurement/suppliers/{id}', { ...byId(id), body })))
export const useSetSupplierActive = () => useProcurementMutation(({ id, active }: { id: number; active: boolean }) =>
  active
    ? call(() => api.POST('/api/v1/procurement/suppliers/{id}/activate', byId(id)))
    : call(() => api.POST('/api/v1/procurement/suppliers/{id}/deactivate', byId(id))))