import { fireEvent, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { RequisitionPage } from './RequisitionPage'

const fetchMock = vi.fn()
const REQ = { id: 4, docNo: 'RQ-8283-00001', status: 'OPEN', requestingLocationId: 21, requestingLocationName: 'Shop B',
  supplyingLocationId: 11, supplyingLocationName: 'Store', createdBy: 'sita', version: 2, transfers: [],
  lines: [{ id: 40, lineNo: 1, productId: 5, productCode: 'PCM500', productName: 'Paracetamol 500', packUnitId: 50,
    packName: 'Tablet', packSize: 1, qty: 60, baseQty: 60, carried: 0, outstanding: 60, availableAtSupplier: 100 }] }
let fills: string[]

beforeEach(() => {
  fills = []
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const request = input instanceof Request ? input : new Request(String(input))
    const url = new URL(request.url, 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') return json(200, { userId: 1, username: 'ram', displayName: 'Ram', mustChangePassword: false, permissions: {} })
    if (/\/requisitions\/4$/.test(url.pathname)) return json(200, REQ)
    if (/\/requisitions\/4\/fill$/.test(url.pathname)) { fills.push(url.pathname); return json(201, { id: 77, status: 'DRAFT' }) }
    return json(404, { code: 'NOT_FOUND' })
  })
})

afterEach(() => {
  clearCsrfCookie()
  vi.unstubAllGlobals()
})

function at(locationId: number) {
  renderWithProviders(
    <MemoryRouter initialEntries={[`/requisitions/${locationId}/4`]}>
      <Routes>
        <Route path="/requisitions/:locationId/:id" element={<RequisitionPage />} />
        <Route path="/transfers/:locationId/:id" element={<div>transfer draft page</div>} />
      </Routes>
    </MemoryRouter>)
}

describe('RequisitionPage', () => {
  it('lets the supplier fill it and opens the transfer draft', async () => {
    at(11)
    fireEvent.click(await screen.findByRole('button', { name: 'Fill' }))
    expect(await screen.findByText('transfer draft page')).toBeTruthy()
    expect(fills).toEqual(['/api/v1/inventory/locations/11/requisitions/4/fill'])
  })

  it('shows the requester Cancel, not Fill', async () => {
    at(21)
    expect(await screen.findByRole('button', { name: 'Cancel request' })).toBeTruthy()
    expect(screen.queryByRole('button', { name: 'Fill' })).toBeNull()
  })
})