import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, call } from '../api/client'
import type { components } from '../api/schema'

type S = components['schemas']
export type LocationOption = S['LocationOption']
export type StockRow = S['StockRow']
export type BatchRow = S['BatchRow']
export type ExpiringRow = S['ExpiringRow']
export type CardRow = S['CardRow']
export type ExpiryState = NonNullable<StockRow['expiryState']>
export type MovementType = NonNullable<CardRow['type']>

export const PAGE_SIZE = 20

export const inventoryKeys = {
  all: ['inventory'] as const,
  locations: ['inventory', 'locations'] as const,
  stock: (loc: number, q: string, page: number) => ['inventory', loc, 'stock', q, page] as const,
  nearExpiry: (loc: number, page: number) => ['inventory', loc, 'near-expiry', page] as const,
  batches: (loc: number, product: number) => ['inventory', loc, 'batches', product] as const,
  card: (loc: number, product: number, page: number) => ['inventory', loc, 'card', product, page] as const,
}

/** Only the locations the user's inventory.read covers (the server filters). */
export function useInventoryLocations() {
  return useQuery({
    queryKey: inventoryKeys.locations,
    queryFn: () => call(() => api.GET('/api/v1/inventory/locations')),
    staleTime: 5 * 60_000,
  })
}

export function useStock(locationId: number | undefined, q: string, page: number) {
  return useQuery({
    queryKey: inventoryKeys.stock(locationId ?? 0, q, page),
    queryFn: () => call(() => api.GET('/api/v1/inventory/locations/{locationId}/stock', { params: {
      path: { locationId: locationId ?? 0 }, query: { q: q || undefined, page, size: PAGE_SIZE } } })),
    enabled: locationId != null,
    placeholderData: keepPreviousData,
  })
}

export function useNearExpiry(locationId: number | undefined, page: number) {
  return useQuery({
    queryKey: inventoryKeys.nearExpiry(locationId ?? 0, page),
    queryFn: () => call(() => api.GET('/api/v1/inventory/locations/{locationId}/near-expiry', { params: {
      path: { locationId: locationId ?? 0 }, query: { page, size: PAGE_SIZE } } })),
    enabled: locationId != null,
    placeholderData: keepPreviousData,
  })
}

export function useBatches(locationId: number, productId?: number) {
  return useQuery({
    queryKey: inventoryKeys.batches(locationId, productId ?? 0),
    queryFn: () => call(() => api.GET('/api/v1/inventory/locations/{locationId}/products/{productId}/batches', {
      params: { path: { locationId, productId: productId ?? 0 } } })),
    enabled: productId != null,
  })
}

export function useStockCard(locationId: number, productId: number | undefined, page: number) {
  return useQuery({
    queryKey: inventoryKeys.card(locationId, productId ?? 0, page),
    queryFn: () => call(() => api.GET('/api/v1/inventory/locations/{locationId}/products/{productId}/card', {
      params: { path: { locationId, productId: productId ?? 0 }, query: { page, size: PAGE_SIZE } } })),
    enabled: productId != null,
    placeholderData: keepPreviousData,
  })
}

// ---- stock documents (opening / adjustments) ----

export type StockDocumentView = S['StockDocumentView']
export type StockDocumentSummary = S['StockDocumentSummary']
export type DocumentStatus = NonNullable<StockDocumentView['status']>
export type DocumentType = NonNullable<StockDocumentView['type']>
export interface DocumentFilters { type?: DocumentType; status?: DocumentStatus }

const documentsKey = (loc: number, f: DocumentFilters, page: number) => ['inventory', loc, 'documents', f, page] as const
const documentKey = (loc: number, id: number) => ['inventory', loc, 'document', id] as const

export function useStockDocuments(locationId: number | undefined, f: DocumentFilters, page: number) {
  return useQuery({
    queryKey: documentsKey(locationId ?? 0, f, page),
    queryFn: () => call(() => api.GET('/api/v1/inventory/locations/{locationId}/documents', { params: {
      path: { locationId: locationId ?? 0 }, query: { type: f.type, status: f.status, page, size: PAGE_SIZE } } })),
    enabled: locationId != null,
    placeholderData: keepPreviousData,
  })
}

export function useStockDocument(locationId: number, documentId: number) {
    return useQuery({
      queryKey: documentKey(locationId, documentId),
      queryFn: () => call(() => api.GET('/api/v1/inventory/locations/{locationId}/documents/{documentId}', {
        params: { path: { locationId, documentId } } })),
      enabled: documentId > 0,
    })
}

export interface Versioned { id: number; version: number }

/** Posting changes stock too: refresh everything for that location. */
function useLocationMutation<V, R>(locationId: number, mutationFn: (v: V) => Promise<R>) {
  const queryClient = useQueryClient()
  return useMutation({ mutationFn, onSuccess: () => queryClient.invalidateQueries({ queryKey: ['inventory', locationId] }) })
}

const at = (locationId: number, documentId: number) => ({ path: { locationId, documentId } })

export const useSubmitDocument = (loc: number) => useLocationMutation(loc, ({ id, version }: Versioned) =>
  call(() => api.POST('/api/v1/inventory/locations/{locationId}/documents/{documentId}/submit', { params: at(loc, id), body: { version } })))
export const usePostDocument = (loc: number) => useLocationMutation(loc, ({ id, version }: Versioned) =>
  call(() => api.POST('/api/v1/inventory/locations/{locationId}/documents/{documentId}/post', { params: at(loc, id), body: { version } })))
export const useCancelDocument = (loc: number) => useLocationMutation(loc, ({ id, version }: Versioned) =>
  call(() => api.POST('/api/v1/inventory/locations/{locationId}/documents/{documentId}/cancel', { params: at(loc, id), body: { version } })))
export const useRejectDocument = (loc: number) => useLocationMutation(loc, ({ id, version, reason }: Versioned & { reason: string }) =>
  call(() => api.POST('/api/v1/inventory/locations/{locationId}/documents/{documentId}/reject', { params: at(loc, id), body: { version, reason } })))

export type DocumentLine = NonNullable<StockDocumentView['lines']>[number]
export type Direction = NonNullable<DocumentLine['direction']>
export type AdjustmentReason = NonNullable<DocumentLine['reason']>
export type LineRequest = S['LineRequest']

export const useCreateDocument = (loc: number) => useLocationMutation(loc, (body: S['CreateRequest']) =>
  call(() => api.POST('/api/v1/inventory/locations/{locationId}/documents', { params: { path: { locationId: loc } }, body })))
export const useUpdateDocument = (loc: number) => useLocationMutation(loc, ({ id, body }: { id: number; body: S['UpdateRequest'] }) =>
  call(() => api.PUT('/api/v1/inventory/locations/{locationId}/documents/{documentId}', { params: at(loc, id), body })))

/** S16: which reasons fit which direction. */
export const REASONS_BY_DIRECTION: Record<Direction, AdjustmentReason[]> = {
  OUT: ['DAMAGED', 'EXPIRED', 'LOST', 'THEFT', 'COUNT_CORRECTION', 'OTHER'],
  IN: ['FOUND', 'COUNT_CORRECTION', 'OTHER'],
}