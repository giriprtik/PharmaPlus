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
export type OverrideAction = 'DISCOUNT_ABOVE_LIMIT' | 'BELOW_COST_SALE' | 'RETURN'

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
  action: OverrideAction; targetRef: string; locationId: number; reason: string
  supervisorUsername: string; supervisorPassword: string
}

/** ADR-016: the supervisor signs in on the cashier's screen; the token is for this cart only. */
export async function requestOverride(o: OverrideInput): Promise<string> {
  const res = await call(() => api.POST('/api/v1/overrides', { body: {
    action: o.action, targetRef: o.targetRef, locationId: o.locationId, reason: o.reason,
    supervisorUsername: o.supervisorUsername, supervisorPassword: o.supervisorPassword } }))
  return res.approvalToken ?? ''
}

export type ReturnableView = S['ReturnableView']
export type ReturnableLine = NonNullable<ReturnableView['lines']>[number]
export type ReturnRequest = S['ReturnRequest']
export type ReturnQuoteView = S['ReturnQuoteView']
export type ReturnView = S['ReturnView']
export type RefundView = NonNullable<ReturnView['refunds']>[number]
export type CreditNotePrintView = S['CreditNotePrintView']

export function useReturnable(locationId: number, invoiceId: number) {
  return useQuery({
    queryKey: ['sales', 'returnable', locationId, invoiceId] as const,
    queryFn: () => call(() => api.GET('/api/v1/sales/locations/{locationId}/invoices/{invoiceId}/returnable', {
      params: { path: { locationId, invoiceId } } })),
    enabled: invoiceId > 0,
  })
}

export function useReturnQuote(locationId: number, request: ReturnRequest, enabled: boolean) {
  return useQuery({
    queryKey: ['sales', 'return-quote', locationId, request] as const,
    queryFn: () => call(() => api.POST('/api/v1/sales/locations/{locationId}/returns/quote', {
      params: { path: { locationId } }, body: request })),
    enabled,
    placeholderData: keepPreviousData,
    retry: false,
  })
}

/** ADR-024 R2: idempotent per clientRef. Refreshes what is still returnable. */
export function useCompleteReturn(locationId: number) {
  const queryClient = useQueryClient()
  return useMutation({
    mutationFn: (body: ReturnRequest) => call(() => api.POST('/api/v1/sales/locations/{locationId}/returns', {
      params: { path: { locationId } }, body })),
    onSuccess: () => queryClient.invalidateQueries({ queryKey: ['sales', 'returnable'] }),
  })
}

export function useCreditNote(locationId: number, returnId: number) {
  return useQuery({
    queryKey: ['sales', 'credit-note', locationId, returnId] as const,
    queryFn: () => call(() => api.GET('/api/v1/sales/locations/{locationId}/returns/{returnId}', {
      params: { path: { locationId, returnId } } })),
    enabled: returnId > 0,
  })
}

export const usePrintCreditNote = (locationId: number) => useMutation({
  mutationFn: (returnId: number) => call(() => api.POST('/api/v1/sales/locations/{locationId}/returns/{returnId}/print', {
    params: { path: { locationId, returnId } } })),
})