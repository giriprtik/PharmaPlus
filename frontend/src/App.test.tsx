import { render, screen, cleanup } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import { AppProviders } from './app/AppProviders'
import { clearCsrfCookie, json, setCsrfCookie } from './test/http'

const fetchMock = vi.fn()
const GLOBAL = [{ level: 'GLOBAL', id: null }]

function user(overrides: object = {}) {
  return {
    userId: 1, username: 'ram', displayName: 'Ram Sharma', mustChangePassword: false,
    permissions: { 'organization.read': GLOBAL }, ...overrides,
  }
}

function renderApp(path = '/') {
  return render(
    <AppProviders>
      <MemoryRouter initialEntries={[path]}>
        <App />
      </MemoryRouter>
    </AppProviders>,
  )
}

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

describe('App', () => {
  it('goes from the login page into the shell without a refresh', async () => {
    fetchMock
      .mockResolvedValueOnce(json(401, { status: 401, code: 'UNAUTHENTICATED' }))   // GET /me
      .mockResolvedValueOnce(json(200, user()))                                      // POST /login
    renderApp()

    const u = userEvent.setup()
    await u.type(await screen.findByLabelText('Username'), 'ram')
    await u.type(screen.getByLabelText('Password'), 'Correct-Horse-1')
    await u.click(screen.getByRole('button', { name: 'Sign in' }))

    expect(await screen.findByText('Welcome, Ram Sharma')).toBeTruthy()
    expect(screen.getByRole('button', { name: /Ram Sharma/ })).toBeTruthy()
    expect(screen.getByText('Organization')).toBeTruthy()
  })

  it('hides menu entries the user has no permission for', async () => {
    fetchMock.mockResolvedValueOnce(json(200, user({ permissions: {} })))
    renderApp()

    expect(await screen.findByText('Welcome, Ram Sharma')).toBeTruthy()
    expect(screen.queryByText('Organization')).toBeNull()
  })

  it('sends a must-change user to the change-password page only', async () => {
    fetchMock.mockResolvedValueOnce(json(200, user({ mustChangePassword: true })))
    renderApp('/companies')

    expect(await screen.findByText('Choose a new password')).toBeTruthy()
    expect(screen.queryByText('Organization')).toBeNull()
  })

  it('shows not found for an unknown page inside the app', async () => {
    fetchMock.mockResolvedValueOnce(json(200, user()))
    renderApp('/no-such-page')

    expect(await screen.findByText('Page not found')).toBeTruthy()
  })

  it('reaches top-level sections by their own URL (regression: routes nested by mistake)', async () => {
    const GLOBAL = [{ level: 'GLOBAL', id: null }]
    const admin = user({
      permissions: {
        'identity.user.read': GLOBAL,
        'platform.settings.manage': GLOBAL,
        'platform.audit.read': GLOBAL,                                        // ← new
        'platform.numbering.manage': GLOBAL,
        'catalog.read': GLOBAL,
        'catalog.manage': GLOBAL,
        'sales.read': GLOBAL,
        'inventory.read': GLOBAL,
      },
    })
    fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
      const url = input instanceof Request ? input.url : String(input)
      if (url.includes('/api/v1/auth/me')) return json(200, admin)
      if (url.includes('/api/v1/calendar/readiness')) return json(200, { level: 'OK', windowDays: 30, findings: [] })
      if (url.includes('/api/v1/calendar/today')) return json(200, {})
      if (url.includes('/api/v1/audit')) return json(200, { items: [], page: 0, size: 50, hasMore: false })   // ← new
      if (url.includes('/api/v1/calendar/years')) return json(200, [])
      if (url.includes('/api/v1/companies')) return json(200, [])
      if (url.includes('/api/v1/catalog/units')) return json(200, [])
      if (url.includes('/api/v1/catalog/products')) return json(200, { items: [], page: 0, size: 20, total: 0 })
      if (url.includes('/api/v1/catalog/categories')) return json(200, [])
      if (url.includes('/api/v1/sales/')) return json(200, { date: '2026-12-11', items: [], page: 0, size: 20, total: 0, dayTotal: 0 })
        
      return json(200, [])                                   // the /users and /settings lists
    })

    renderApp('/users')
    expect(await screen.findByRole('heading', { name: 'Users' })).toBeTruthy()
    expect(screen.queryByText('Page not found')).toBeNull()
    cleanup()

    renderApp('/settings')
    expect(await screen.findByRole('heading', { name: 'Settings' })).toBeTruthy()
    expect(screen.queryByText('Page not found')).toBeNull()
    cleanup()                                                                  // ← new

    renderApp('/audit')                                                        // ← new
    expect(await screen.findByRole('heading', { name: 'Audit log' })).toBeTruthy()
    expect(screen.queryByText('Page not found')).toBeNull()

    cleanup()
    renderApp('/calendar')
    expect(await screen.findByRole('heading', { name: 'Nepali calendar' })).toBeTruthy()
    expect(screen.queryByText('Page not found')).toBeNull()

    cleanup()
    renderApp('/numbering')
    expect(await screen.findByRole('heading', { name: 'Document numbers' })).toBeTruthy()
    expect(screen.queryByText('Page not found')).toBeNull()

    cleanup()
    renderApp('/catalog')
    expect(await screen.findByRole('heading', { name: 'Catalogue setup' })).toBeTruthy()
    expect(screen.queryByText('Page not found')).toBeNull()

    cleanup()
    renderApp('/products')
    expect(await screen.findByRole('heading', { name: 'Products' })).toBeTruthy()
    expect(screen.queryByText('Page not found')).toBeNull()


    cleanup()
    renderApp('/sales/invoices')
    expect(await screen.findByRole('heading', { name: 'Sales invoices' })).toBeTruthy()
    expect(screen.queryByText('Page not found')).toBeNull()

  })
})