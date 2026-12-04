import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, call } from '../api/client'
import type { components } from '../api/schema'

type S = components['schemas']
export type UnitView = S['UnitView']
export type ManufacturerView = S['ManufacturerView']
export type GenericView = S['GenericView']

export const PAGE_SIZE = 20

export const catalogKeys = {
  all: ['catalog'] as const,
  units: ['catalog', 'units'] as const,
  manufacturers: (q: string, page: number) => ['catalog', 'manufacturers', q, page] as const,
  generics: (q: string, page: number) => ['catalog', 'generics', q, page] as const,
}

// ---- reads ----

export function useUnits() {
  return useQuery({ queryKey: catalogKeys.units, queryFn: () => call(() => api.GET('/api/v1/catalog/units')) })
}

export function useManufacturers(q: string, page: number) {
  return useQuery({
    queryKey: catalogKeys.manufacturers(q, page),
    queryFn: () => call(() => api.GET('/api/v1/catalog/manufacturers',
      { params: { query: { q: q || undefined, page, size: PAGE_SIZE } } })),
    placeholderData: keepPreviousData,                 // keep the table while the next page loads
  })
}

export function useGenerics(q: string, page: number) {
  return useQuery({
    queryKey: catalogKeys.generics(q, page),
    queryFn: () => call(() => api.GET('/api/v1/catalog/generics',
      { params: { query: { q: q || undefined, page, size: PAGE_SIZE } } })),
    placeholderData: keepPreviousData,
  })
}

// ---- writes: any catalogue change refreshes every catalogue list (they're small; products show these names) ----

function useCatalogMutation<V, R>(mutationFn: (variables: V) => Promise<R>) {
  const queryClient = useQueryClient()
  return useMutation({ mutationFn, onSuccess: () => queryClient.invalidateQueries({ queryKey: catalogKeys.all }) })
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

/** Typed per resource: openapi-fetch needs literal paths, so no string building. 7b adds categories and custom fields. */
export type ToggleResource = 'units' | 'manufacturers' | 'generics'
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
}

export const useSetActive = () => useCatalogMutation(
  ({ resource, id, active }: { resource: ToggleResource; id: number; active: boolean }) => TOGGLES[resource](id, active))