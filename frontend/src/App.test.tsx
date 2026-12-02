import { render, screen } from '@testing-library/react'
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
})