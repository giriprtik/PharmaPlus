import { keepPreviousData, useQuery } from '@tanstack/react-query'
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