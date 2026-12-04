import type { TFunction } from 'i18next'
import type { BsDate } from './types'

type MonthKey = `platform.months.m${1 | 2 | 3 | 4 | 5 | 6 | 7 | 8 | 9 | 10 | 11 | 12}`

/** "2083-08-17" (sortable, the API's format). */
export function formatBs(date: BsDate | null | undefined): string {
  if (!date?.year || !date.month || !date.day) return ''
  return `${date.year}-${String(date.month).padStart(2, '0')}-${String(date.day).padStart(2, '0')}`
}

/** "Mangsir 17, 2083" (for people). */
export function formatBsLong(date: BsDate | null | undefined, t: TFunction): string {
  if (!date?.year || !date.month || !date.day || date.month < 1 || date.month > 12) return ''
  return `${t(`platform.months.m${date.month}` as MonthKey)} ${date.day}, ${date.year}`
}

/** An ISO date from the API ("2027-04-14") as a readable date in the user's locale. */
export function formatAd(iso: string | null | undefined): string {
  if (!iso) return ''
  const [y, m, d] = iso.split('-').map(Number)
  return new Date(y, m - 1, d).toLocaleDateString(undefined, { year: 'numeric', month: 'short', day: 'numeric' })
}