import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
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

export type DayListView = S['DayListView']
export type InvoiceSummary = NonNullable<DayListView['items']>[number]
export type PrintView = S['PrintView']
export const PAGE_SIZE = 20

/** Idempotent per clientRef (S2): retrying the same cart never sells twice. A sale refreshes the day lists. */
export function useCompleteSale(locationId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: SaleRequest) => call(() => api.POST('/api/v1/sales/locations/{locationId}/invoices', {
      params: { path: { locationId } }, body })),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['sales', 'day'] }),
  })
}

export function useDayList(locationId: number | undefined, date: string, q: string, page: number) {
  return useQuery({
    queryKey: ['sales', 'day', locationId ?? 0, date, q, page] as const,
    queryFn: () => call(() => api.GET('/api/v1/sales/locations/{locationId}/invoices', { params: {
      path: { locationId: locationId ?? 0 }, query: { date, q: q || undefined, page, size: PAGE_SIZE } } })),
    enabled: locationId != null,
    placeholderData: keepPreviousData,
  })
}

export function useInvoice(locationId: number, invoiceId: number) {
  return useQuery({
    queryKey: ['sales', 'invoice', locationId, invoiceId] as const,
    queryFn: () => call(() => api.GET('/api/v1/sales/locations/{locationId}/invoices/{invoiceId}', {
      params: { path: { locationId, invoiceId } } })),
    enabled: invoiceId > 0,
  })
}

/** Records the print on the server first: copy 1 is the original, later ones print as copies. */
export const usePrintInvoice = (locationId: number) => useMutation({
  mutationFn: (invoiceId: number) => call(() => api.POST('/api/v1/sales/locations/{locationId}/invoices/{invoiceId}/print', {
    params: { path: { locationId, invoiceId } } })),
})

/** Today in Nepal as YYYY-MM-DD (the invoice date the server uses). */
export const nepalToday = () => new Intl.DateTimeFormat('en-CA', { timeZone: 'Asia/Kathmandu' }).format(new Date())

export const nepalTime = (iso?: string, withDate = false) => (iso ? new Date(iso).toLocaleString('en-GB', {
  timeZone: 'Asia/Kathmandu', hour: '2-digit', minute: '2-digit', ...(withDate ? { day: '2-digit', month: 'short', year: 'numeric' } : {}),
}) : '')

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