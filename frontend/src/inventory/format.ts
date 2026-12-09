/** Quantities: Nepali grouping (1,00,000), up to 3 decimals. */
export const formatQty = (n?: number | null) =>
    n == null ? '' : Number(n).toLocaleString('en-IN', { maximumFractionDigits: 3 })
  
  /** Ledger times are UTC instants; show them in Nepal time. */
  export const formatDateTime = (iso?: string | null) =>
    iso ? new Date(iso).toLocaleString('en-GB', { timeZone: 'Asia/Kathmandu', dateStyle: 'medium', timeStyle: 'short' }) : ''