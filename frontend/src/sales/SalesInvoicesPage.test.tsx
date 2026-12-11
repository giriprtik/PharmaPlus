import { fireEvent, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { SalesInvoicesPage } from './SalesInvoicesPage'

const fetchMock = vi.fn()
const LOCATIONS = [{ id: 11, code: 'SHOP1', name: 'Front shop', type: 'RETAIL_STORE', branchId: 2, branchName: 'Main',
  companyId: 1, companyName: 'Acme', allowsSale: true }]
const DAY = { date: '2026-12-11', page: 0, size: 20, total: 2, dayTotal: 15,
  items: [
    { id: 8, docNo: 'SI-8283-00002', issuedAt: '2026-12-11T05:00:00Z', cashier: 'ram', customerName: 'Sita Rai', total: 9, paymentMethods: ['CASH', 'QR'] },
    { id: 7, docNo: 'SI-8283-00001', issuedAt: '2026-12-11T04:00:00Z', cashier: 'ram', customerName: null, total: 6, paymentMethods: ['CASH'] },
  ] }
let listUrls: URL[]

beforeEach(() => {
  listUrls = []
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const request = input instanceof Request ? input : new Request(String(input))
    const url = new URL(request.url, 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') {
      return json(200, { userId: 1, username: 'u', displayName: 'U', mustChangePassword: false,
        permissions: { 'sales.read': [{ level: 'LOCATION', id: 11 }], 'inventory.read': [{ level: 'LOCATION', id: 11 }] } })
    }
    if (url.pathname === '/api/v1/inventory/locations') return json(200, LOCATIONS)
    if (url.pathname === '/api/v1/sales/locations/11/invoices') { listUrls.push(url); return json(200, DAY) }
    return json(404, { code: 'NOT_FOUND' })
  })
})

afterEach(() => {
  clearCsrfCookie()
  vi.unstubAllGlobals()
})

function renderPage() {
  renderWithProviders(
    <MemoryRouter initialEntries={['/sales/invoices']}>
      <Routes>
        <Route path="/sales/invoices" element={<SalesInvoicesPage />} />
        <Route path="/sales/invoices/:locationId/:invoiceId" element={<div>invoice page</div>} />
      </Routes>
    </MemoryRouter>)
}

describe('SalesInvoicesPage', () => {
  it('lists the day with its total, searches, and opens an invoice', async () => {
    renderPage()
    expect(await screen.findByText('SI-8283-00002')).toBeTruthy()
    expect(screen.getByText(/15\.00/)).toBeTruthy()
    expect(listUrls[0].searchParams.get('date')).toMatch(/^\d{4}-\d{2}-\d{2}$/)

    const search = screen.getByLabelText('Invoice no., customer or PAN')
    fireEvent.change(search, { target: { value: 'sita' } })
    fireEvent.keyDown(search, { key: 'Enter', code: 'Enter', keyCode: 13, charCode: 13 })
    await vi.waitFor(() => expect(listUrls.some((u) => u.searchParams.get('q') === 'sita')).toBe(true))

    fireEvent.click(screen.getByText('SI-8283-00001'))
    expect(await screen.findByText('invoice page')).toBeTruthy()
  })
})