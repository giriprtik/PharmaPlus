import { keepPreviousData, useMutation, useQuery } from '@tanstack/react-query'
import { api, call } from '../api/client'
import type { components } from '../api/schema'

type S = components['schemas']
export type SaleRequest = S['SaleRequest']
export type QuoteView = S['QuoteView']
export type InvoiceView = S['InvoiceView']
export type SaleLineView = NonNullable<QuoteView['lines']>[number]
export type TenderRequest = S['TenderRequest']
export type Problem = NonNullable<QuoteView['problems']>[number]
export type Shortage = NonNullable<QuoteView['shortages']>[number]
export type TenderMethod = 'CASH' | 'CARD' | 'QR'
export type OverrideAction = 'DISCOUNT_ABOVE_LIMIT' | 'BELOW_COST_SALE'

/** Display only: the server computes every amount (ADR-023). */
export const money = (n?: number) =>
  (n ?? 0).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })

/** Price + FEFO plan for the cart; stock untouched. POST, but cached by cart content like a read. */
export function useQuote(locationId: number | undefined, request: SaleRequest) {
  return useQuery({
    queryKey: ['sales', 'quote', locationId ?? 0, request] as const,
    queryFn: () => call(() => api.POST('/api/v1/sales/locations/{locationId}/quote', {
      params: { path: { locationId: locationId ?? 0 } }, body: request })),
    enabled: locationId != null && (request.lines?.length ?? 0) > 0,
    placeholderData: keepPreviousData,
    retry: false,
  })
}

/** Idempotent per clientRef (S2): retrying the same cart never sells twice. */
export const useCompleteSale = (locationId: number) => useMutation({
  mutationFn: (body: SaleRequest) => call(() => api.POST('/api/v1/sales/locations/{locationId}/invoices', {
    params: { path: { locationId } }, body })),
})

export interface OverrideInput {
  action: OverrideAction; clientRef: string; locationId: number; reason: string
  supervisorUsername: string; supervisorPassword: string
}

/** ADR-016: the supervisor signs in on the cashier's screen; the token is for this cart only. */
export async function requestOverride(o: OverrideInput): Promise<string> {
  const res = await call(() => api.POST('/api/v1/overrides', { body: {
    action: o.action, targetRef: `SALE:${o.clientRef}`, locationId: o.locationId, reason: o.reason,
    supervisorUsername: o.supervisorUsername, supervisorPassword: o.supervisorPassword } }))
  return res.approvalToken ?? ''
}