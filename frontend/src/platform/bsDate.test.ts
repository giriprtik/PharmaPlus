import { describe, expect, it } from 'vitest'
import i18n from '../i18n'
import { formatBs, formatBsLong } from './bsDate'

describe('bsDate', () => {
  it('formats for the API and for people', () => {
    expect(formatBs({ year: 2083, month: 8, day: 7 })).toBe('2083-08-07')
    expect(formatBsLong({ year: 2083, month: 8, day: 17 }, i18n.t)).toBe('Mangsir 17, 2083')
  })

  it('returns an empty string for missing parts', () => {
    expect(formatBs(undefined)).toBe('')
    expect(formatBsLong({ year: 2083, month: 13, day: 1 }, i18n.t)).toBe('')
  })
})