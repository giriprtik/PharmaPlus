import { fireEvent, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { CatalogSetupPage } from './CatalogSetupPage'

const fetchMock = vi.fn()
const COMPANY = [{ level: 'COMPANY', id: 1 }]
const UNITS = [
  { id: 1, code: 'TABLET', name: 'Tablet', active: true, version: 0 },
  { id: 2, code: 'METRE', name: 'Metre', active: false, version: 1 },
]
let permissions: Record<string, unknown>

beforeEach(() => {
  permissions = { 'catalog.read': COMPANY }
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const request = input instanceof Request ? input : new Request(String(input))
    const url = new URL(request.url, 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') {
      return json(200, { userId: 1, username: 'u', displayName: 'U', mustChangePassword: false, permissions })
    }
    if (url.pathname === '/api/v1/catalog/units' && request.method === 'POST') {
      return json(201, { id: 3, code: 'STRIP_X', name: 'Strip X', active: true, version: 0 })
    }
    if (url.pathname === '/api/v1/catalog/units') return json(200, UNITS)
    if (url.pathname === '/api/v1/catalog/manufacturers') return json(200, { items: [], page: 0, size: 20, total: 0 })
    return json(404, {})
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

const requests = () => fetchMock.mock.calls.map(([input]) => input).filter((r): r is Request => r instanceof Request)

describe('CatalogSetupPage', () => {
  it('lets a company-level reader see the units, without changing anything', async () => {
    renderWithProviders(<CatalogSetupPage />)

    expect(await screen.findByText('TABLET')).toBeTruthy()
    expect(screen.getByText('Inactive')).toBeTruthy()
    expect(screen.queryByRole('button', { name: 'Add' })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Edit' })).toBeNull()
  })

  it('lets a manager add a unit', async () => {
    permissions = { 'catalog.read': COMPANY, 'catalog.manage': COMPANY }
    renderWithProviders(<CatalogSetupPage />)

    fireEvent.click(await screen.findByRole('button', { name: 'Add' }))
    const dialog = await screen.findByRole('dialog')
    fireEvent.change(within(dialog).getByLabelText('Code'), { target: { value: 'STRIP_X' } })
    fireEvent.change(within(dialog).getByLabelText('Name'), { target: { value: 'Strip X' } })
    fireEvent.click(within(dialog).getByRole('button', { name: 'Save' }))

    await vi.waitFor(async () => {
      const post = requests().find((r) => r.method === 'POST' && r.url.endsWith('/api/v1/catalog/units'))
      expect(post).toBeTruthy()
      expect(await post!.clone().json()).toEqual({ code: 'STRIP_X', name: 'Strip X' })
    })
  })

  it('searches manufacturers on the server', async () => {
    renderWithProviders(<CatalogSetupPage />)

    fireEvent.click(await screen.findByRole('tab', { name: 'Manufacturers' }))
    const search = await screen.findByPlaceholderText('Search code or name')
    fireEvent.change(search, { target: { value: 'cipla' } })
    fireEvent.keyDown(search, { key: 'Enter', code: 'Enter', keyCode: 13 })

    await vi.waitFor(() => {
      expect(requests().some((r) => r.url.includes('/api/v1/catalog/manufacturers') && r.url.includes('q=cipla'))).toBe(true)
    })
  })
})