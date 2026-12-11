import type { Problem, SaleRequest, Shortage, TenderRequest } from './salesApi'

export interface CartLine {
  key: string; productId: number; label: string; packUnitId?: number; qty: number; discountPercent?: number
}
export interface Cart {
  clientRef: string; lines: CartLine[]; invoiceDiscountPercent?: number
  customerName?: string; customerPan?: string; prescriberName?: string; prescriberNmcNo?: string; patientName?: string
}
export interface Tokens { discount?: string; belowCost?: string }

let seq = 0
const nextKey = () => `line-${++seq}`
const clean = (s?: string) => (s && s.trim() ? s.trim() : undefined)

/** A new cart gets a new clientRef; keep it across retries, replace it only after success or "New sale". */
export function newCart(): Cart {
  return { clientRef: crypto.randomUUID(), lines: [] }
}

/** Same product + same pack again → one more of it; otherwise a new row. */
export function addProduct(cart: Cart, productId: number, label: string, packUnitId?: number): Cart {
  const same = packUnitId != null && cart.lines.find((l) => l.productId === productId && l.packUnitId === packUnitId)
  if (same) return updateLine(cart, same.key, { qty: same.qty + 1 })
  return { ...cart, lines: [...cart.lines, { key: nextKey(), productId, label, packUnitId, qty: 1 }] }
}

export function updateLine(cart: Cart, key: string, patch: Partial<Omit<CartLine, 'key'>>): Cart {
  return { ...cart, lines: cart.lines.map((l) => (l.key === key ? { ...l, ...patch } : l)) }
}

export function removeLine(cart: Cart, key: string): Cart {
  return { ...cart, lines: cart.lines.filter((l) => l.key !== key) }
}

/**
 * The request for quote/complete. Rows without a pack or qty yet are left out, so rowKeys[n-1] is the row
 * behind the server's line n (problems, shortages and quote lines all use 1-based request positions).
 */
export function toRequest(cart: Cart, payments: TenderRequest[] = [], tokens: Tokens = {}) {
  const ready = cart.lines.filter((l) => l.packUnitId != null && l.qty > 0)
  const request: SaleRequest = {
    clientRef: cart.clientRef,
    lines: ready.map((l) => ({ productId: l.productId, packUnitId: l.packUnitId, qty: l.qty, discountPercent: l.discountPercent })),
    invoiceDiscountPercent: cart.invoiceDiscountPercent,
    customerName: clean(cart.customerName), customerPan: clean(cart.customerPan),
    prescriberName: clean(cart.prescriberName), prescriberNmcNo: clean(cart.prescriberNmcNo),
    patientName: clean(cart.patientName),
    payments, discountOverrideToken: tokens.discount, belowCostOverrideToken: tokens.belowCost,
  }
  return { request, rowKeys: ready.map((l) => l.key) }
}

/** Problems per cart row (by key), plus the whole-sale ones (line 0 or a line we can't place). */
export function problemsByRow(problems: Problem[] | undefined, rowKeys: string[]) {
  const rows: Record<string, string[]> = {}
  const sale: string[] = []
  for (const p of problems ?? []) {
    const key = p.line != null && p.line > 0 ? rowKeys[p.line - 1] : undefined
    if (key) (rows[key] ??= []).push(p.code ?? '')
    else if (p.code && !sale.includes(p.code)) sale.push(p.code)
  }
  return { rows, sale }
}

export function shortagesByRow(shortages: Shortage[] | undefined, rowKeys: string[]) {
  const rows: Record<string, number> = {}
  for (const s of shortages ?? []) {
    const key = s.line != null ? rowKeys[s.line - 1] : undefined
    if (key) rows[key] = s.available ?? 0
  }
  return rows
}