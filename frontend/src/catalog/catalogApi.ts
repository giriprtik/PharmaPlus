import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, call } from '../api/client'
import type { components } from '../api/schema'

type S = components['schemas']
export type UnitView = S['UnitView']
export type ManufacturerView = S['ManufacturerView']
export type GenericView = S['GenericView']
export type CategoryView = S['CategoryView']
export type CustomFieldView = S['CustomFieldView']
export type CustomFieldType = NonNullable<CustomFieldView['type']>
export type ProductSummary = S['ProductSummary']
export type ProductView = S['ProductView']
export type ProductRequest = S['ProductRequest']
export type BarcodeMatch = S['BarcodeMatch']
export type ProductFilters = { q: string; kind?: ProductView['kind']; categoryId?: number; active?: boolean }

export const PAGE_SIZE = 20

export const catalogKeys = {
  all: ['catalog'] as const,
  units: ['catalog', 'units'] as const,
  manufacturers: (q: string, page: number) => ['catalog', 'manufacturers', q, page] as const,
  generics: (q: string, page: number) => ['catalog', 'generics', q, page] as const,
  categories: ['catalog', 'categories'] as const,
  customFields: ['catalog', 'custom-fields'] as const,
  products: (f: ProductFilters, page: number) => ['catalog', 'products', f, page] as const,
  product: (id: number) => ['catalog', 'product', id] as const,
}

// ---- reads ----

export function useUnits() {
  return useQuery({ queryKey: catalogKeys.units, queryFn: () => call(() => api.GET('/api/v1/catalog/units')) })
}

export function useManufacturers(q: string, page: number, active?: boolean) {
    return useQuery({
      queryKey: [...catalogKeys.manufacturers(q, page), active] as const,
      queryFn: () => call(() => api.GET('/api/v1/catalog/manufacturers',
        { params: { query: { q: q || undefined, page, size: PAGE_SIZE, active } } })),
      placeholderData: keepPreviousData,
    })
}

export function useGenerics(q: string, page: number, active?: boolean) {
    return useQuery({
      queryKey: [...catalogKeys.generics(q, page), active] as const,
      queryFn: () => call(() => api.GET('/api/v1/catalog/generics',
        { params: { query: { q: q || undefined, page, size: PAGE_SIZE, active } } })),
      placeholderData: keepPreviousData,
    })
  }

/** Flat list (small); the screen builds the tree. */
export function useCategories() {
    return useQuery({ queryKey: catalogKeys.categories, queryFn: () => call(() => api.GET('/api/v1/catalog/categories')) })
  }
  
  export function useCustomFields() {
    return useQuery({ queryKey: catalogKeys.customFields, queryFn: () => call(() => api.GET('/api/v1/catalog/custom-fields')) })
  }

// ---- writes: any catalogue change refreshes every catalogue list (they're small; products show these names) ----

function useCatalogMutation<V, R>(mutationFn: (variables: V) => Promise<R>) {
  const queryClient = useQueryClient()
  return useMutation({ mutationFn, onSuccess: () => queryClient.invalidateQueries({ queryKey: catalogKeys.all }) })
}

export function useProducts(f: ProductFilters, page: number) {
    return useQuery({
      queryKey: catalogKeys.products(f, page),
      queryFn: () => call(() => api.GET('/api/v1/catalog/products', { params: { query: {
        q: f.q || undefined, kind: f.kind, categoryId: f.categoryId, active: f.active, page, size: PAGE_SIZE } } })),
      placeholderData: keepPreviousData,
    })
  }
  
  export function useProduct(id?: number) {
    return useQuery({
      queryKey: catalogKeys.product(id ?? 0),
      queryFn: () => call(() => api.GET('/api/v1/catalog/products/{id}', path(id ?? 0))),
      enabled: id != null,
    })
  }
  
  export const useCreateProduct = () => useCatalogMutation((body: ProductRequest) =>
    call(() => api.POST('/api/v1/catalog/products', { body })))
  export const useUpdateProduct = () => useCatalogMutation(({ id, body }: Update<ProductRequest>) =>
    call(() => api.PUT('/api/v1/catalog/products/{id}', { ...path(id), body })))
  
  /** POS-style lookup: product + the exact pack the barcode belongs to. 404 BARCODE_NOT_FOUND when unknown. */
  export function lookupBarcode(code: string) {
    return call(() => api.GET('/api/v1/catalog/barcodes/{code}', { params: { path: { code } } }))
  }

type Update<B> = { id: number; body: B }
const path = (id: number) => ({ params: { path: { id } } })

export const useCreateUnit = () => useCatalogMutation((body: S['CreateUnitRequest']) =>
  call(() => api.POST('/api/v1/catalog/units', { body })))
export const useUpdateUnit = () => useCatalogMutation(({ id, body }: Update<S['UpdateUnitRequest']>) =>
  call(() => api.PUT('/api/v1/catalog/units/{id}', { ...path(id), body })))

export const useCreateManufacturer = () => useCatalogMutation((body: S['CreateManufacturerRequest']) =>
  call(() => api.POST('/api/v1/catalog/manufacturers', { body })))
export const useUpdateManufacturer = () => useCatalogMutation(({ id, body }: Update<S['UpdateManufacturerRequest']>) =>
  call(() => api.PUT('/api/v1/catalog/manufacturers/{id}', { ...path(id), body })))

export const useCreateGeneric = () => useCatalogMutation((body: S['CreateGenericRequest']) =>
  call(() => api.POST('/api/v1/catalog/generics', { body })))
export const useUpdateGeneric = () => useCatalogMutation(({ id, body }: Update<S['UpdateGenericRequest']>) =>
  call(() => api.PUT('/api/v1/catalog/generics/{id}', { ...path(id), body })))

export const useCreateCategory = () => useCatalogMutation((body: S['CreateCategoryRequest']) =>
  call(() => api.POST('/api/v1/catalog/categories', { body })))
export const useUpdateCategory = () => useCatalogMutation(({ id, body }: Update<S['UpdateCategoryRequest']>) =>
  call(() => api.PUT('/api/v1/catalog/categories/{id}', { ...path(id), body })))
  
export const useCreateCustomField = () => useCatalogMutation((body: S['CreateCustomFieldRequest']) =>
  call(() => api.POST('/api/v1/catalog/custom-fields', { body })))
export const useUpdateCustomField = () => useCatalogMutation(({ id, body }: Update<S['UpdateCustomFieldRequest']>) =>
  call(() => api.PUT('/api/v1/catalog/custom-fields/{id}', { ...path(id), body })))

/** Typed per resource: openapi-fetch needs literal paths, so no string building. 7b adds categories and custom fields. */
export type ToggleResource = 'units' | 'manufacturers' | 'generics' | 'categories' | 'custom-fields' | 'products'
const TOGGLES: Record<ToggleResource, (id: number, active: boolean) => Promise<unknown>> = {
  units: (id, active) => active
    ? call(() => api.POST('/api/v1/catalog/units/{id}/activate', path(id)))
    : call(() => api.POST('/api/v1/catalog/units/{id}/deactivate', path(id))),
  manufacturers: (id, active) => active
    ? call(() => api.POST('/api/v1/catalog/manufacturers/{id}/activate', path(id)))
    : call(() => api.POST('/api/v1/catalog/manufacturers/{id}/deactivate', path(id))),
  generics: (id, active) => active
    ? call(() => api.POST('/api/v1/catalog/generics/{id}/activate', path(id)))
    : call(() => api.POST('/api/v1/catalog/generics/{id}/deactivate', path(id))),
  categories: (id, active) => active
    ? call(() => api.POST('/api/v1/catalog/categories/{id}/activate', path(id)))
    : call(() => api.POST('/api/v1/catalog/categories/{id}/deactivate', path(id))),
  'custom-fields': (id, active) => active
    ? call(() => api.POST('/api/v1/catalog/custom-fields/{id}/activate', path(id)))
    : call(() => api.POST('/api/v1/catalog/custom-fields/{id}/deactivate', path(id))),  
  products: (id, active) => active
    ? call(() => api.POST('/api/v1/catalog/products/{id}/activate', path(id)))
    : call(() => api.POST('/api/v1/catalog/products/{id}/deactivate', path(id))),
}

export const useSetActive = () => useCatalogMutation(
  ({ resource, id, active }: { resource: ToggleResource; id: number; active: boolean }) => TOGGLES[resource](id, active))