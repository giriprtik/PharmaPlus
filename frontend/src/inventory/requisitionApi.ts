import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, call } from '../api/client'
import type { components } from '../api/schema'

type S = components['schemas']
export type RequisitionView = S['RequisitionView']
export type RequisitionLineView = NonNullable<RequisitionView['lines']>[number]
export type RequisitionSummary = S['RequisitionSummary']
export type RequisitionStatus = NonNullable<RequisitionView['status']>
export type RequisitionDirection = 'MINE' | 'TO_SUPPLY'
export const PAGE_SIZE = 20

const at = (locationId: number, id: number) => ({ path: { locationId, id } })

function useInventoryMutation<V, R>(mutationFn: (v: V) => Promise<R>) {
  const queryClient = useQueryClient()
  return useMutation({ mutationFn, onSuccess: () => queryClient.invalidateQueries({ queryKey: ['inventory'] }) })
}

export function useRequisitions(locationId: number | undefined, direction: RequisitionDirection, status: RequisitionStatus | undefined, page: number) {
  return useQuery({
    queryKey: ['inventory', 'requisitions', locationId ?? 0, direction, status, page] as const,
    queryFn: () => call(() => api.GET('/api/v1/inventory/locations/{locationId}/requisitions', { params: {
      path: { locationId: locationId ?? 0 }, query: { direction, status, page, size: PAGE_SIZE } } })),
    enabled: locationId != null,
    placeholderData: keepPreviousData,
  })
}

export function useRequisition(locationId: number, id: number) {
  return useQuery({
    queryKey: ['inventory', 'requisition', locationId, id] as const,
    queryFn: () => call(() => api.GET('/api/v1/inventory/locations/{locationId}/requisitions/{id}', { params: at(locationId, id) })),
    enabled: id > 0,
  })
}

export const useCreateRequisition = (locationId: number) => useInventoryMutation((body: S['CreateRequisitionRequest']) =>
  call(() => api.POST('/api/v1/inventory/locations/{locationId}/requisitions', { params: { path: { locationId } }, body })))

export const useCancelRequisition = (locationId: number) =>
  useInventoryMutation(({ id, version }: { id: number; version: number }) =>
    call(() => api.POST('/api/v1/inventory/locations/{locationId}/requisitions/{id}/cancel', { params: at(locationId, id), body: { version } })))

/** Fills everything outstanding (FEFO at this location); returns the transfer draft. */
export const useFillRequisition = (locationId: number) =>
  useInventoryMutation(({ id, version }: { id: number; version: number }) =>
    call(() => api.POST('/api/v1/inventory/locations/{locationId}/requisitions/{id}/fill', { params: at(locationId, id), body: { version } })))