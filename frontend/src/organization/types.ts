import type { components } from '../api/schema'

type Schemas = components['schemas']

export type Company = Schemas['CompanyResponse']
export type CreateCompany = Schemas['CreateCompanyRequest']
export type UpdateCompany = Schemas['UpdateCompanyRequest']
export type Branch = Schemas['BranchResponse']
export type CreateBranch = Schemas['CreateBranchRequest']
export type UpdateBranch = Schemas['UpdateBranchRequest']
export type OrgLocation = Schemas['LocationResponse']          // not "Location": that's the browser's window.location type
export type CreateLocation = Schemas['CreateLocationRequest']
export type UpdateLocation = Schemas['UpdateLocationRequest']
export type LocationType = CreateLocation['type']

export const LOCATION_TYPES: LocationType[] = [
  'RETAIL_STORE', 'MAIN_STORE', 'WAREHOUSE', 'OPD', 'IPD_WARD', 'ER', 'OT', 'QUARANTINE', 'DISPOSAL', 'IN_TRANSIT',
]

/** Mirrors LocationType.canAllowSale() on the backend, which enforces it (SALE_NOT_ALLOWED). */
export const NO_SALE_TYPES: readonly LocationType[] = ['QUARANTINE', 'DISPOSAL', 'IN_TRANSIT']