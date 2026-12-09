import { useCallback, useState } from 'react'
import type { LocationOption } from './inventoryApi'

const KEY = 'pharmaplus.inventory.locationId'

/**
 * The location the stock screens show. Remembered per browser (a convenience only: the server checks every request).
 * A remembered id the user no longer has falls back to the first allowed location.
 */
export function useCurrentLocation(options?: LocationOption[]) {
  const [chosen, setChosen] = useState<number | undefined>(readStored)
  const locationId = options?.some((o) => o.id === chosen) ? chosen : options?.[0]?.id
  const choose = useCallback((id: number) => {
    setChosen(id)
    try { localStorage.setItem(KEY, String(id)) } catch { /* storage unavailable: just don't remember */ }
  }, [])
  return [locationId, choose] as const
}

function readStored(): number | undefined {
  try {
    const raw = localStorage.getItem(KEY)
    const id = raw == null ? NaN : Number(raw)
    return Number.isInteger(id) ? id : undefined
  } catch {
    return undefined
  }
}