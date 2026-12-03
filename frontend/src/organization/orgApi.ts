import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api, call } from '../api/client'
import { ApiError } from '../api/errors'
import type { CreateBranch, CreateCompany, CreateLocation, UpdateBranch, UpdateCompany, UpdateLocation } from './types'

/** Cache keys mirror the URL hierarchy, so invalidating a company also refreshes what's under it. */
export const orgKeys = {
  companies: ['companies'] as const,
  company: (c: number) => ['companies', c] as const,
  branches: (c: number) => ['companies', c, 'branches'] as const,
  branch: (c: number, b: number) => ['companies', c, 'branches', b] as const,
  locations: (c: number, b: number) => ['companies', c, 'branches', b, 'locations'] as const,
}

const isConflict = (error: unknown) => error instanceof ApiError && error.code === 'CONCURRENT_MODIFICATION'

// ---- companies -------------------------------------------------------------------------------

export function useCompanies(enabled = true) {
    return useQuery({ queryKey: orgKeys.companies, queryFn: () => call(() => api.GET('/api/v1/companies')), enabled })
}

export function useCompany(companyId: number) {
  return useQuery({
    queryKey: orgKeys.company(companyId),
    queryFn: () => call(() => api.GET('/api/v1/companies/{companyId}', { params: { path: { companyId } } })),
    enabled: Number.isFinite(companyId),
  })
}

export function useCreateCompany() {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: CreateCompany) => call(() => api.POST('/api/v1/companies', { body })),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: orgKeys.companies, exact: true }),
  })
}

export function useUpdateCompany(companyId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: UpdateCompany) =>
      call(() => api.PUT('/api/v1/companies/{companyId}', { params: { path: { companyId } }, body })),
    onSuccess: (saved) => {
      queryClient.setQueryData(orgKeys.company(companyId), saved)
      void queryClient.invalidateQueries({ queryKey: orgKeys.companies, exact: true })
    },
    onError: (error) => {
      if (isConflict(error)) void queryClient.invalidateQueries({ queryKey: orgKeys.company(companyId), exact: true })
    },
  })
}

// ---- branches --------------------------------------------------------------------------------

export function useBranches(companyId: number) {
  return useQuery({
    queryKey: orgKeys.branches(companyId),
    queryFn: () => call(() => api.GET('/api/v1/companies/{companyId}/branches', { params: { path: { companyId } } })),
    enabled: Number.isFinite(companyId),
  })
}

export function useBranch(companyId: number, branchId: number) {
  return useQuery({
    queryKey: orgKeys.branch(companyId, branchId),
    queryFn: () => call(() => api.GET('/api/v1/companies/{companyId}/branches/{branchId}', {
      params: { path: { companyId, branchId } },
    })),
    enabled: Number.isFinite(companyId) && Number.isFinite(branchId),
  })
}

export function useCreateBranch(companyId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: CreateBranch) =>
      call(() => api.POST('/api/v1/companies/{companyId}/branches', { params: { path: { companyId } }, body })),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: orgKeys.branches(companyId), exact: true }),
  })
}

export function useUpdateBranch(companyId: number, branchId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: UpdateBranch) => call(() => api.PUT('/api/v1/companies/{companyId}/branches/{branchId}', {
      params: { path: { companyId, branchId } }, body,
    })),
    onSuccess: (saved) => {
      queryClient.setQueryData(orgKeys.branch(companyId, branchId), saved)
      void queryClient.invalidateQueries({ queryKey: orgKeys.branches(companyId), exact: true })
    },
    onError: (error) => {
      if (isConflict(error)) void queryClient.invalidateQueries({ queryKey: orgKeys.branch(companyId, branchId), exact: true })
    },
  })
}

// ---- locations -------------------------------------------------------------------------------

export function useLocations(companyId: number, branchId: number) {
  return useQuery({
    queryKey: orgKeys.locations(companyId, branchId),
    queryFn: () => call(() => api.GET('/api/v1/companies/{companyId}/branches/{branchId}/locations', {
      params: { path: { companyId, branchId } },
    })),
    enabled: Number.isFinite(companyId) && Number.isFinite(branchId),
  })
}

export function useCreateLocation(companyId: number, branchId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: CreateLocation) => call(() => api.POST('/api/v1/companies/{companyId}/branches/{branchId}/locations', {
      params: { path: { companyId, branchId } }, body,
    })),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: orgKeys.locations(companyId, branchId), exact: true }),
  })
}

export function useUpdateLocation(companyId: number, branchId: number, locationId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: UpdateLocation) =>
      call(() => api.PUT('/api/v1/companies/{companyId}/branches/{branchId}/locations/{locationId}', {
        params: { path: { companyId, branchId, locationId } }, body,
      })),
    onSettled: () => queryClient.invalidateQueries({ queryKey: orgKeys.locations(companyId, branchId), exact: true }),
  })
}