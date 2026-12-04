import { fireEvent, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { CalendarPage } from './CalendarPage'

const fetchMock = vi.fn()
const GLOBAL = [{ level: 'GLOBAL', id: null }]
const YEARS = [
  { year: 2083, startsOn: '2026-04-14', days: [31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30], totalDays: 365,
    status: 'PUBLISHED_SOURCES', version: 3 },
  { year: 2082, startsOn: '2025-04-14', days: [31, 31, 32, 31, 31, 31, 30, 29, 30, 29, 30, 30], totalDays: 365,
    status: 'OFFICIAL', version: 4, updatedBy: 'ramesh.admin', updatedAt: '2026-12-01T05:00:00Z' },
]

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const url = new URL(input instanceof Request ? input.url : String(input), 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') {
      return json(200, { userId: 1, username: 'admin', displayName: 'Admin', mustChangePassword: false,
        permissions: { 'platform.settings.manage': GLOBAL } })
    }
    if (url.pathname === '/api/v1/calendar/years') return json(200, YEARS)
    if (url.pathname === '/api/v1/calendar/today') return json(200, {})
    if (url.pathname === '/api/v1/calendar/years/2083/confirm') return json(200, { ...YEARS[0], status: 'OFFICIAL' })
    if (url.pathname === '/api/v1/calendar/to-bs') {
      return json(200, { bs: { year: 2082, month: 4, day: 1 }, ad: '2025-07-17', fiscalYear: '2082/83', status: 'OFFICIAL' })
    }
    return json(404, {})
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

const posts = () => fetchMock.mock.calls.map(([input]) => input)
  .filter((r): r is Request => r instanceof Request && r.method === 'POST')

describe('CalendarPage', () => {
  it('shows each year with its status, and Confirm only where needed', async () => {
    renderWithProviders(<CalendarPage />)

    expect(await screen.findByText('2083')).toBeTruthy()
    expect(screen.getByText('Not yet confirmed')).toBeTruthy()
    expect(screen.getByText('Confirmed')).toBeTruthy()
    expect(screen.getByText(/ramesh\.admin/)).toBeTruthy()
    expect(screen.getAllByRole('button', { name: 'Confirm' })).toHaveLength(1)
  })

  it('confirms only after the check box, sending the version it saw', async () => {
    renderWithProviders(<CalendarPage />)

    fireEvent.click(await screen.findByRole('button', { name: 'Confirm' }))
    const dialog = await screen.findByRole('dialog')
    const ok = within(dialog).getByRole('button', { name: 'Confirm' })
    expect(ok.hasAttribute('disabled')).toBe(true)                      // not before the check box

    fireEvent.click(within(dialog).getByRole('checkbox'))
    fireEvent.click(ok)

    await vi.waitFor(async () => {
      const post = posts().find((r) => r.url.includes('/years/2083/confirm'))
      expect(post).toBeTruthy()
      expect(await post!.clone().json()).toEqual({ version: 3 })
    })
  })
})