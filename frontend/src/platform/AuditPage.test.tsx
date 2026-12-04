import { fireEvent, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { AuditPage } from './AuditPage'

const fetchMock = vi.fn()
const GLOBAL = [{ level: 'GLOBAL', id: null }]
const ENTRY = {
  id: 9, occurredAt: '2026-12-04T04:00:00Z', actorId: 1, actorName: 'ramesh.admin', action: 'USER_PROFILE_UPDATED',
  entityType: 'AppUser', entityId: '5', clientIp: '192.168.1.20', correlationId: 'abc-123',
  before: { displayName: 'Sita', email: null }, after: { displayName: 'Sita Rai', email: null },
}

function serve(pages: Record<number, { items: object[]; hasMore: boolean }>) {
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const url = new URL(input instanceof Request ? input.url : String(input), 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') {
      return json(200, { userId: 1, username: 'admin', displayName: 'Admin', mustChangePassword: false,
        permissions: { 'platform.audit.read': GLOBAL } })
    }
    const page = Number(url.searchParams.get('page') ?? 0)
    return json(200, { ...pages[page], page, size: 50 })
  })
}

const requestedUrls = () => fetchMock.mock.calls
  .map(([input]) => (input instanceof Request ? input.url : String(input)))
  .filter((u) => u.includes('/api/v1/audit'))

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

describe('AuditPage', () => {
  it('lists entries with readable actions and links users', async () => {
    serve({ 0: { items: [ENTRY], hasMore: false } })
    renderWithProviders(<MemoryRouter><AuditPage /></MemoryRouter>)

    expect(await screen.findByText('Profile changed')).toBeTruthy()
    expect(screen.getByText('ramesh.admin')).toBeTruthy()
    expect(screen.getByRole('link', { name: 'User #5' }).getAttribute('href')).toBe('/users/5')
    expect(screen.queryByRole('button', { name: 'Load more' })).toBeNull()
  })

  it('shows before and after when a row is expanded', async () => {
    serve({ 0: { items: [ENTRY], hasMore: false } })
    renderWithProviders(<MemoryRouter><AuditPage /></MemoryRouter>)

    fireEvent.click(await screen.findByRole('button', { name: /expand row/i }))

    expect(await screen.findByText('Sita Rai')).toBeTruthy()
    expect(screen.getByText('Sita')).toBeTruthy()
    expect(screen.getByText('abc-123')).toBeTruthy()
  })

  it('loads the next page only when the server says there is more', async () => {
    serve({ 0: { items: [ENTRY], hasMore: true }, 1: { items: [{ ...ENTRY, id: 8, action: 'LOGIN_SUCCEEDED' }], hasMore: false } })
    renderWithProviders(<MemoryRouter><AuditPage /></MemoryRouter>)

    fireEvent.click(await screen.findByRole('button', { name: 'Load more' }))

    expect(await screen.findByText('Signed in')).toBeTruthy()
    expect(requestedUrls().some((u) => u.includes('page=1'))).toBe(true)
    expect(screen.queryByRole('button', { name: 'Load more' })).toBeNull()
})

    it('starts with the filters from the address (links from other screens)', async () => {
    serve({ 0: { items: [ENTRY], hasMore: false } })
    renderWithProviders(<MemoryRouter initialEntries={['/audit?actorId=1']}><AuditPage /></MemoryRouter>)

    await screen.findByText('Profile changed')
    expect(requestedUrls().some((u) => u.includes('actorId=1'))).toBe(true)
    })
})