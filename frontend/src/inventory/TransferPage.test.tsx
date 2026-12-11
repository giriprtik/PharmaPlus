import { fireEvent, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { TransferPage } from './TransferPage'

const fetchMock = vi.fn()
const BASE = { id: 7, docNo: 'TR-8283-00001', kind: 'BETWEEN_BRANCHES', fromLocationId: 11, fromLocationName: 'Store',
  toLocationId: 21, toLocationName: 'Shop B', createdBy: 'ram', version: 3,
  lines: [{ id: 70, lineNo: 1, productId: 5, productName: 'Paracetamol 500', batchId: 9, batchNo: 'H1', expiryDate: '2028-12-31', qty: 40 }] }
let transfer: Record<string, unknown>
let bodies: Record<string, unknown>[]

beforeEach(() => {
  bodies = []
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const request = input instanceof Request ? input : new Request(String(input))
    const url = new URL(request.url, 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') return json(200, { userId: 1, username: 'sita', displayName: 'Sita', mustChangePassword: false, permissions: {} })
    if (/\/transfers\/7$/.test(url.pathname)) return json(200, transfer)
    if (/\/transfers\/7\/(dispatch|receive)$/.test(url.pathname)) {
      bodies.push({ path: url.pathname, ...(await request.clone().json()) })
      return json(200, { ...transfer, status: 'RECEIVED' })
    }
    return json(404, { code: 'NOT_FOUND' })
  })
})

afterEach(() => {
  clearCsrfCookie()
  vi.unstubAllGlobals()
})

function at(locationId: number) {
  renderWithProviders(
    <MemoryRouter initialEntries={[`/transfers/${locationId}/7`]}>
      <Routes><Route path="/transfers/:locationId/:id" element={<TransferPage />} /></Routes>
    </MemoryRouter>)
}

describe('TransferPage', () => {
  it('lets the source dispatch a draft between branches', async () => {
    transfer = { ...BASE, status: 'DRAFT' }
    at(11)
    fireEvent.click(await screen.findByRole('button', { name: 'Dispatch' }))
    await vi.waitFor(() => expect(bodies[0]).toMatchObject({ path: '/api/v1/inventory/locations/11/transfers/7/dispatch', version: 3 }))
  })

  it('lets the destination enter what arrived and confirm', async () => {
    transfer = { ...BASE, status: 'DISPATCHED', dispatchedBy: 'ram' }
    at(21)
    expect(await screen.findByText('Count what arrived. Dispatched by ram — someone else must receive it.')).toBeTruthy()
    fireEvent.change(screen.getByLabelText('Received'), { target: { value: '38' } })
    fireEvent.blur(screen.getByLabelText('Received'))
    fireEvent.click(screen.getByRole('button', { name: 'Confirm receipt' }))
    await vi.waitFor(() => expect(bodies[0]).toMatchObject({ lines: [{ lineId: 70, receivedQty: 38 }], version: 3 }))
  })
})