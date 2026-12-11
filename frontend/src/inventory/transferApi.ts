import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, call } from '../api/client'
import type { components } from '../api/schema'

type S = components['schemas']
export type TransferView = S['TransferView']
export type TransferLineView = NonNullable<TransferView['lines']>[number]
export type TransferSummary = S['TransferSummary']
export type TransferStatus = NonNullable<TransferView['status']>
export type DiscrepancyView = S['DiscrepancyView']
export type PeerLocation = S['LocationOption']
export type Direction = 'OUT' | 'IN'

export const PAGE_SIZE = 20
const path = (locationId: number) => ({ path: { locationId } })
const at = (locationId: number, id: number) => ({ path: { locationId, id } })

/** Any transfer change can move stock: refresh every inventory query. */
function useInventoryMutation<V, R>(mutationFn: (v: V) => Promise<R>) {
  const queryClient = useQueryClient()
  return useMutation({ mutationFn, onSuccess: () => queryClient.invalidateQueries({ queryKey: ['inventory'] }) })
}

export function usePeerLocations(locationId: number | undefined) {
  return useQuery({
    queryKey: ['inventory', 'peers', locationId ?? 0] as const,
    queryFn: () => call(() => api.GET('/api/v1/inventory/locations/{locationId}/peer-locations', { params: path(locationId ?? 0) })),
    enabled: locationId != null,
  })
}

export function useTransfers(locationId: number | undefined, direction: Direction, status: TransferStatus | undefined, page: number) {
  return useQuery({
    queryKey: ['inventory', 'transfers', locationId ?? 0, direction, status, page] as const,
    queryFn: () => call(() => api.GET('/api/v1/inventory/locations/{locationId}/transfers', { params: {
      ...path(locationId ?? 0), query: { direction, status, page, size: PAGE_SIZE } } })),
    enabled: locationId != null,
    placeholderData: keepPreviousData,
  })
}

export function useTransfer(locationId: number, id: number) {
  return useQuery({
    queryKey: ['inventory', 'transfer', locationId, id] as const,
    queryFn: () => call(() => api.GET('/api/v1/inventory/locations/{locationId}/transfers/{id}', { params: at(locationId, id) })),
    enabled: id > 0,
  })
}

export const useCreateTransfer = (locationId: number) => useInventoryMutation((body: S['CreateTransferRequest']) =>
  call(() => api.POST('/api/v1/inventory/locations/{locationId}/transfers', { params: path(locationId), body })))

export const useUpdateTransfer = (locationId: number) =>
  useInventoryMutation(({ id, body }: { id: number; body: S['UpdateTransferRequest'] }) =>
    call(() => api.PUT('/api/v1/inventory/locations/{locationId}/transfers/{id}', { params: at(locationId, id), body })))

export type TransferAction = 'post' | 'dispatch' | 'cancel'

export const useTransferAction = (locationId: number) =>
  useInventoryMutation(({ id, action, version }: { id: number; action: TransferAction; version: number }) => {
    const opts = { params: at(locationId, id), body: { version } }
    if (action === 'post') return call(() => api.POST('/api/v1/inventory/locations/{locationId}/transfers/{id}/post', opts))
    if (action === 'dispatch') return call(() => api.POST('/api/v1/inventory/locations/{locationId}/transfers/{id}/dispatch', opts))
    return call(() => api.POST('/api/v1/inventory/locations/{locationId}/transfers/{id}/cancel', opts))
  })

export const useReceiveTransfer = (locationId: number) =>
  useInventoryMutation(({ id, body }: { id: number; body: S['ReceiveRequest'] }) =>
    call(() => api.POST('/api/v1/inventory/locations/{locationId}/transfers/{id}/receive', { params: at(locationId, id), body })))

export function useDiscrepancies(locationId: number | undefined, open: boolean) {
  return useQuery({
    queryKey: ['inventory', 'discrepancies', locationId ?? 0, open] as const,
    queryFn: () => call(() => api.GET('/api/v1/inventory/locations/{locationId}/discrepancies', { params: {
      ...path(locationId ?? 0), query: { open } } })),
    enabled: locationId != null,
  })
}

export const useProposeDiscrepancy = (locationId: number) =>
  useInventoryMutation(({ id, body }: { id: number; body: S['ProposeRequest'] }) =>
    call(() => api.POST('/api/v1/inventory/locations/{locationId}/discrepancies/{id}/propose', { params: at(locationId, id), body })))

export const useConfirmDiscrepancy = (locationId: number) =>
  useInventoryMutation(({ id, version }: { id: number; version: number }) =>
    call(() => api.POST('/api/v1/inventory/locations/{locationId}/discrepancies/{id}/confirm', { params: at(locationId, id), body: { version } })))