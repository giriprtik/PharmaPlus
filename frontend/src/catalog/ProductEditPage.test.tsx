import { fireEvent, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { ProductEditPage } from './ProductEditPage'

const fetchMock = vi.fn()
const COMPANY = [{ level: 'COMPANY', id: 1 }]

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const request = input instanceof Request ? input : new Request(String(input))
    const url = new URL(request.url, 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') {
      return json(200, { userId: 1, username: 'm', displayName: 'M', mustChangePassword: false,
        permissions: { 'catalog.read': COMPANY, 'catalog.manage': COMPANY } })
    }
    if (url.pathname === '/api/v1/catalog/units') return json(200, [{ id: 1, code: 'TABLET', name: 'Tablet', active: true, version: 0 }])
    if (url.pathname === '/api/v1/catalog/categories' || url.pathname === '/api/v1/catalog/custom-fields') return json(200, [])
    if (url.pathname === '/api/v1/catalog/manufacturers' || url.pathname === '/api/v1/catalog/generics') {
      return json(200, { items: [], page: 0, size: 20, total: 0 })
    }
    if (url.pathname === '/api/v1/catalog/products' && request.method === 'POST') {
      return json(422, { status: 422, code: 'PRODUCT_RULES_VIOLATED', title: 'Unprocessable',
        violations: ['COMPOSITION_REQUIRED'], customFields: {} })
    }
    return json(404, {})
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

const requests = () => fetchMock.mock.calls.map(([input]) => input).filter((r): r is Request => r instanceof Request)

describe('ProductEditPage', () => {
  it('sends the whole product and shows each broken rule in words', async () => {
    renderWithProviders(
      <MemoryRouter initialEntries={['/products/new']}>
        <Routes><Route path="/products/new" element={<ProductEditPage />} /></Routes>
      </MemoryRouter>)

    const save = await screen.findByRole('button', { name: 'Save' })          // appears once the user's rights load
    await vi.waitFor(() => expect(requests().some((r) => r.url.endsWith('/api/v1/catalog/units'))).toBe(true))
    fireEvent.change(screen.getByLabelText('Code'), { target: { value: 'CET-500' } })
    fireEvent.change(screen.getByLabelText('Name'), { target: { value: 'Cetamol 500' } })
    fireEvent.click(save)

    expect(await screen.findByText('A medicine needs at least one ingredient.')).toBeTruthy()
    const post = requests().find((r) => r.method === 'POST' && r.url.endsWith('/api/v1/catalog/products'))
    expect(await post!.clone().json()).toMatchObject({
      code: 'CET-500', kind: 'MEDICINE', baseUnitId: 1, controlledClass: 'NONE', ingredients: [],
      packs: [{ name: 'Tablet', baseQty: 1, base: true, defaultSale: true, defaultPurchase: true }],
    })
  })
})
