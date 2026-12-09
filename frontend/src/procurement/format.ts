/** NPR with paisa, Nepali grouping: 1,23,456.78 */
export const formatMoney = (n?: number | null) =>
    n == null ? '' : Number(n).toLocaleString('en-IN', { minimumFractionDigits: 2, maximumFractionDigits: 2 })
  
  /** Preview only (the server decides): gross − discount, each rounded to the paisa like PurchaseLineMath. */
  export function lineNet(qty?: number, rate?: number, discountPercent?: number): number | undefined {
    if (qty == null || rate == null) return undefined
    const round2 = (x: number) => Math.round((x + Number.EPSILON) * 100) / 100
    const gross = round2(qty * rate)
    return round2(gross - round2(gross * (discountPercent ?? 0) / 100))
  }