import { describe, expect, it } from 'vitest'
import { fiscalYearStart, patternProblem, renderNumber } from './numbering'

describe('number patterns (same rules as NumberPattern on the server)', () => {
  it('renders like the server', () => {
    expect(renderNumber('SI-{FY_SHORT}-{SEQ}', 6, 2082, 1)).toBe('SI-82/83-000001')
    expect(renderNumber('{FY}/GRN/{SEQ}', 4, 2082, 57)).toBe('2082/83/GRN/0057')
    expect(renderNumber('{SEQ}-{FY_SHORT}', 3, 2099, 999)).toBe('999-99/00')
  })

  it.each([
    ['', 6, 'BLANK'],
    ['SI-{FY_SHORT}', 6, 'SEQ_COUNT'],
    ['{SEQ}-{SEQ}-{FY}', 6, 'SEQ_COUNT'],
    ['SI-{SEQ}', 6, 'FISCAL_YEAR_COUNT'],
    ['{FY}-{FY_SHORT}-{SEQ}', 6, 'FISCAL_YEAR_COUNT'],
    ['SI-{FY}-{DATE}-{SEQ}', 6, 'UNKNOWN_TOKEN'],
    ['si-{FY}-{SEQ}', 6, 'INVALID_CHARACTERS'],
    ['SI {FY}-{SEQ}', 6, 'INVALID_CHARACTERS'],
    ['SI-{FY}-{SEQ}', 0, 'WIDTH_OUT_OF_RANGE'],
    ['SI-{FY}-{SEQ}', 11, 'WIDTH_OUT_OF_RANGE'],
    ['ABCDEFGHIJKLMNOPQRSTUVWXYZ-0123456789-{FY}-{SEQ}', 6, 'TOO_LONG'],
  ])('rejects %s (width %i) with %s', (pattern, width, problem) => {
    expect(patternProblem(pattern, width)).toBe(problem)
  })

  it('accepts a good pattern and reads the fiscal year start', () => {
    expect(patternProblem('SI-{FY_SHORT}-{SEQ}', 6)).toBeNull()
    expect(fiscalYearStart('2083/84')).toBe(2083)
    expect(fiscalYearStart(undefined)).toBeUndefined()
  })
})