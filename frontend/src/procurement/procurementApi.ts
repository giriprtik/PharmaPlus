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

  // ---- goods receipts ----

export type ReceiptView = S['ReceiptView']
export type ReceiptSummary = S['ReceiptSummary']
export type ReceiptLineView = NonNullable<ReceiptView['lines']>[number]
export type ReceiptLineRequest = S['ReceiptLineRequest']
export type ReceiptStatus = NonNullable<ReceiptView['status']>

export function useReceipts(locationId: number | undefined, status: ReceiptStatus | undefined, page: number) {
  return useQuery({
    queryKey: ['procurement', 'receipts', locationId ?? 0, status, page] as const,
    queryFn: () => call(() => api.GET('/api/v1/procurement/locations/{locationId}/receipts', { params: {
      path: { locationId: locationId ?? 0 }, query: { status, page, size: PAGE_SIZE } } })),
    enabled: locationId != null,
    placeholderData: keepPreviousData,
  })
}

export function useReceipt(locationId: number, receiptId: number) {
  return useQuery({
    queryKey: ['procurement', 'receipt', locationId, receiptId] as const,
    queryFn: () => call(() => api.GET('/api/v1/procurement/locations/{locationId}/receipts/{receiptId}', {
      params: { path: { locationId, receiptId } } })),
    enabled: receiptId > 0,
  })
}

export const useCreateReceipt = (locationId: number) => useProcurementMutation((body: S['CreateReceiptRequest']) =>
  call(() => api.POST('/api/v1/procurement/locations/{locationId}/receipts', { params: { path: { locationId } }, body })))

export const useUpdateReceipt = (locationId: number) =>
  useProcurementMutation(({ id, body }: { id: number; body: S['UpdateReceiptRequest'] }) =>
    call(() => api.PUT('/api/v1/procurement/locations/{locationId}/receipts/{receiptId}', {
      params: { path: { locationId, receiptId: id } }, body })))

export const useReceiptAction = (locationId: number) =>
  useProcurementMutation(({ id, version, action }: { id: number; version: number; action: 'post' | 'cancel' }) => {
    const params = { path: { locationId, receiptId: id } }
    const body = { version }
    return action === 'post'
      ? call(() => api.POST('/api/v1/procurement/locations/{locationId}/receipts/{receiptId}/post', { params, body }))
      : call(() => api.POST('/api/v1/procurement/locations/{locationId}/receipts/{receiptId}/cancel', { params, body }))
  })

/** Open orders for the "receive against" picker: ORDERED + PARTIAL. */
export function useOpenOrders(locationId: number) {
  const ordered = useOrders(locationId, 'ORDERED', 0)
  const partial = useOrders(locationId, 'PARTIAL', 0)
  return { items: [...(ordered.data?.items ?? []), ...(partial.data?.items ?? [])], loading: ordered.isFetching || partial.isFetching }
}

// ---- supplier returns (ADR-024 R9–R11) ----

export type SupplierReturnView = S['SupplierReturnView']
export type SupplierReturnSummary = S['SupplierReturnSummary']
export type SupplierReturnStatus = NonNullable<SupplierReturnView['status']>
export type SupplierReturnLineRequest = S['SupplierReturnLineRequest']
export type ReturnableReceiptView = S['ReturnableReceiptView']
export type ReturnableReceiptLine = NonNullable<ReturnableReceiptView['lines']>[number]

export function useReceiptReturnable(locationId: number, receiptId: number) {
  return useQuery({
    queryKey: ['procurement', 'receipt-returnable', locationId, receiptId] as const,
    queryFn: () => call(() => api.GET('/api/v1/procurement/locations/{locationId}/receipts/{receiptId}/returnable', {
      params: { path: { locationId, receiptId } } })),
    enabled: receiptId > 0,
  })
}

export function useSupplierReturns(locationId: number | undefined, status: SupplierReturnStatus | undefined, page: number) {
  return useQuery({
    queryKey: ['procurement', 'supplier-returns', locationId ?? 0, status, page] as const,
    queryFn: () => call(() => api.GET('/api/v1/procurement/locations/{locationId}/supplier-returns', { params: {
      path: { locationId: locationId ?? 0 }, query: { status, page, size: PAGE_SIZE } } })),
    enabled: locationId != null,
    placeholderData: keepPreviousData,
  })
}

export function useSupplierReturn(locationId: number, returnId: number) {
  return useQuery({
    queryKey: ['procurement', 'supplier-return', locationId, returnId] as const,
    queryFn: () => call(() => api.GET('/api/v1/procurement/locations/{locationId}/supplier-returns/{returnId}', {
      params: { path: { locationId, returnId } } })),
    enabled: returnId > 0,
  })
}

export const useCreateSupplierReturn = (locationId: number) => useProcurementMutation((body: S['CreateSupplierReturnRequest']) =>
  call(() => api.POST('/api/v1/procurement/locations/{locationId}/supplier-returns', { params: { path: { locationId } }, body })))

export const useUpdateSupplierReturn = (locationId: number) =>
  useProcurementMutation(({ id, body }: { id: number; body: S['UpdateSupplierReturnRequest'] }) =>
    call(() => api.PUT('/api/v1/procurement/locations/{locationId}/supplier-returns/{returnId}', {
      params: { path: { locationId, returnId: id } }, body })))

export const useSupplierReturnAction = (locationId: number) =>
  useProcurementMutation(({ id, action, version }: { id: number; action: 'post' | 'cancel'; version: number }) =>
    action === 'post'
      ? call(() => api.POST('/api/v1/procurement/locations/{locationId}/supplier-returns/{returnId}/post', {
          params: { path: { locationId, returnId: id } }, body: { version } }))
      : call(() => api.POST('/api/v1/procurement/locations/{locationId}/supplier-returns/{returnId}/cancel', {
          params: { path: { locationId, returnId: id } }, body: { version } })))