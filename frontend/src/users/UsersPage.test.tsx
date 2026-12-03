import { screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, routeFetch, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { UsersPage } from './UsersPage'

const fetchMock = vi.fn()
const GLOBAL = [{ level: 'GLOBAL', id: null }]
const me = (permissions: object) => () =>
  json(200, { userId: 1, username: 'admin', displayName: 'Admin', mustChangePassword: false, permissions })
const USERS = () => json(200, [
  { id: 2, username: 'sita', displayName: 'Sita Rai', active: true, locked: true, mustChangePassword: false },
  { id: 3, username: 'ram', displayName: 'Ram KC', active: false, locked: false, mustChangePassword: true },
])

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

describe('UsersPage', () => {
  it('lists users with their status', async () => {
    routeFetch(fetchMock, {
      'GET /api/v1/auth/me': me({ 'identity.user.read': GLOBAL, 'identity.user.manage': GLOBAL }),
      'GET /api/v1/users': USERS,
    })
    renderWithProviders(<MemoryRouter><UsersPage /></MemoryRouter>)

    expect(await screen.findByText('sita')).toBeTruthy()
    expect(screen.getByText('Locked')).toBeTruthy()
    expect(screen.getByText('Inactive')).toBeTruthy()
    expect(screen.getByText('Must change password')).toBeTruthy()
    expect(await screen.findByRole('button', { name: /New user/ })).toBeTruthy()
  })

  it('hides "New user" without manage permission', async () => {
    routeFetch(fetchMock, {
      'GET /api/v1/auth/me': me({ 'identity.user.read': GLOBAL }),
      'GET /api/v1/users': USERS,
    })
    renderWithProviders(<MemoryRouter><UsersPage /></MemoryRouter>)

    expect(await screen.findByText('sita')).toBeTruthy()
    expect(screen.queryByRole('button', { name: /New user/ })).toBeNull()
  })
})