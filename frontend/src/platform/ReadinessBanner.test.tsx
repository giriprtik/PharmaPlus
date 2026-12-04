import { screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, routeFetch, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { ReadinessBanner } from './ReadinessBanner'
import { MemoryRouter } from 'react-router'

const fetchMock = vi.fn()
const GLOBAL = [{ level: 'GLOBAL', id: null }]
const me = (permissions: object) => () =>
  json(200, { userId: 1, username: 'admin', displayName: 'Admin', mustChangePassword: false, permissions })

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

describe('ReadinessBanner', () => {
  it('warns admins when next year is not confirmed', async () => {
    routeFetch(fetchMock, {
      'GET /api/v1/auth/me': me({ 'platform.settings.manage': GLOBAL }),
      'GET /api/v1/calendar/readiness': () => json(200, {
        level: 'REVIEW_NEEDED', windowDays: 30, today: { year: 2083, month: 12, day: 10 },
        findings: [{ issue: 'NEXT_YEAR_UNCONFIRMED', bsYear: 2084, startsOn: '2027-04-14', daysUntil: 20 }],
      }),
    })
    renderWithProviders(<MemoryRouter><ReadinessBanner /></MemoryRouter>)

    expect(await screen.findByText(/BS 2084 starts on/)).toBeTruthy()
    expect(screen.getByText(/\(20 days\)/)).toBeTruthy()
  })

  it('says billing will stop when next year is missing', async () => {
    routeFetch(fetchMock, {
      'GET /api/v1/auth/me': me({ 'platform.settings.manage': GLOBAL }),
      'GET /api/v1/calendar/readiness': () => json(200, {
        level: 'CRITICAL', windowDays: 30, today: { year: 2090, month: 12, day: 10 },
        findings: [{ issue: 'NEXT_YEAR_MISSING', bsYear: 2091, startsOn: '2034-04-14', daysUntil: 20 }],
      }),
    })
    renderWithProviders(<MemoryRouter><ReadinessBanner /></MemoryRouter>)

    expect(await screen.findByText(/billing will stop/)).toBeTruthy()
  })

  it('never asks the server without the permission', async () => {
    routeFetch(fetchMock, { 'GET /api/v1/auth/me': me({}) })
    const { container } = renderWithProviders(<MemoryRouter><ReadinessBanner /></MemoryRouter>)

    await new Promise((r) => setTimeout(r, 50))
    expect(container.textContent).toBe('')
    expect(fetchMock.mock.calls.some(([url]) => String(url).includes('/calendar/readiness'))).toBe(false)
  })
})