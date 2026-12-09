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

    // ---- purchase orders ----

export type OrderView = S['OrderView']
export type OrderSummary = S['OrderSummary']
export type OrderLineView = NonNullable<OrderView['lines']>[number]
export type OrderLineRequest = S['OrderLineRequest']
export type OrderStatus = NonNullable<OrderView['status']>

export function useOrders(locationId: number | undefined, status: OrderStatus | undefined, page: number) {
  return useQuery({
    queryKey: ['procurement', 'orders', locationId ?? 0, status, page] as const,
    queryFn: () => call(() => api.GET('/api/v1/procurement/locations/{locationId}/orders', { params: {
      path: { locationId: locationId ?? 0 }, query: { status, page, size: PAGE_SIZE } } })),
    enabled: locationId != null,
    placeholderData: keepPreviousData,
  })
}

export function useOrder(locationId: number, orderId: number) {
  return useQuery({
    queryKey: ['procurement', 'order', locationId, orderId] as const,
    queryFn: () => call(() => api.GET('/api/v1/procurement/locations/{locationId}/orders/{orderId}', {
      params: { path: { locationId, orderId } } })),
    enabled: orderId > 0,
  })
}

export const useCreateOrder = (locationId: number) => useProcurementMutation((body: S['CreateOrderRequest']) =>
  call(() => api.POST('/api/v1/procurement/locations/{locationId}/orders', { params: { path: { locationId } }, body })))

export const useUpdateOrder = (locationId: number) =>
  useProcurementMutation(({ id, body }: { id: number; body: S['UpdateOrderRequest'] }) =>
    call(() => api.PUT('/api/v1/procurement/locations/{locationId}/orders/{orderId}', {
      params: { path: { locationId, orderId: id } }, body })))

export type OrderAction = 'order' | 'cancel' | 'close'

export const useOrderAction = (locationId: number) =>
  useProcurementMutation(({ id, version, action }: { id: number; version: number; action: OrderAction }) => {
    const params = { path: { locationId, orderId: id } }
    const body = { version }
    if (action === 'order') return call(() => api.POST('/api/v1/procurement/locations/{locationId}/orders/{orderId}/order', { params, body }))
    if (action === 'cancel') return call(() => api.POST('/api/v1/procurement/locations/{locationId}/orders/{orderId}/cancel', { params, body }))
    return call(() => api.POST('/api/v1/procurement/locations/{locationId}/orders/{orderId}/close', { params, body }))
  })