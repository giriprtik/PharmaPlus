import { fireEvent, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { PurchaseOrderEditPage } from './PurchaseOrderEditPage'
import { PurchaseOrderPage } from './PurchaseOrderPage'

const fetchMock = vi.fn()
const ANY = [{ level: 'BRANCH', id: 2 }]
const AMOUNTS = { gross: 2500, discount: 0, net: 2500, vat: 0, total: 2500 }
const ORDER = {
  id: 7, docNo: null, status: 'DRAFT', locationId: 11, supplierId: 3, supplierName: 'Himal Pharma', supplierPan: '301234567',
  orderDate: null, expectedDate: null, note: null, createdBy: 'ram', createdAt: '2026-12-09T05:00:00Z', orderedBy: null,
  orderedAt: null, closedBy: null, closedAt: null, version: 2, vatRatePercent: 13, totals: AMOUNTS,
  lines: [{ id: 70, lineNo: 1, productId: 5, productCode: 'PCM500', productName: 'Paracetamol 500', packUnitId: 51,
    packName: 'Box', packSize: 100, vatable: false, qty: 10, freeQty: 0, rate: 250, discountPercent: 0, receivedQty: 0,
    amounts: AMOUNTS }],
}

let order: Record<string, unknown>
let permissions: Record<string, unknown>
let sent: { path: string; method: string; body: unknown }[]
let actionReply: () => Response

beforeEach(() => {
  order = { ...ORDER }
  permissions = { 'procurement.read': ANY, 'procurement.order.manage': ANY, 'catalog.read': ANY }
  sent = []
  actionReply = () => json(200, { ...order, status: 'ORDERED', docNo: 'PO-83/84-0001', version: 4 })
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const request = input instanceof Request ? input : new Request(String(input))
    const url = new URL(request.url, 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') {
      return json(200, { userId: 1, username: 'ram', displayName: 'Ram', mustChangePassword: false, permissions })
    }
    if (url.pathname === '/api/v1/procurement/suppliers') return json(200, { items: [], page: 0, size: 20, total: 0 })
    if (url.pathname === '/api/v1/catalog/products') return json(200, { items: [], page: 0, size: 20, total: 0 })
    if (url.pathname === '/api/v1/catalog/products/5') {
      return json(200, { id: 5, code: 'PCM500', name: 'Paracetamol 500',
        packs: [{ id: 51, name: 'Box', baseQty: 100, purchasable: true, active: true }] })      // pack field
    }
    if (url.pathname === '/api/v1/procurement/locations/11/orders/7' && request.method === 'GET') return json(200, order)
    if (url.pathname.startsWith('/api/v1/procurement/locations/11/orders/7') && request.method !== 'GET') {
      sent.push({ path: url.pathname, method: request.method, body: await request.json() })
      return url.pathname.endsWith('/7') ? json(200, order) : actionReply()
    }
    return json(404, { code: 'NOT_FOUND' })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

const renderAt = (path: string) => renderWithProviders(
  <MemoryRouter initialEntries={[path]}>
    <Routes>
      <Route path="/purchase-orders/:locationId/:orderId/edit" element={<PurchaseOrderEditPage />} />
      <Route path="/purchase-orders/:locationId/:orderId" element={<PurchaseOrderPage />} />
    </Routes>
  </MemoryRouter>)

describe('purchase order screens', () => {
  it('places a draft order with the version it showed', async () => {
    renderAt('/purchase-orders/11/7')
    expect(await screen.findByText(/Paracetamol 500/)).toBeTruthy()
    fireEvent.click(await screen.findByRole('button', { name: 'Place order' }))
    fireEvent.click(await screen.findByRole('button', { name: 'OK' }))
    await waitFor(() => expect(sent).toEqual([{ path: '/api/v1/procurement/locations/11/orders/7/order', method: 'POST', body: { version: 2 } }]))
  })

  it('offers only Close on a partly received order', async () => {
    order = { ...ORDER, status: 'PARTIAL', docNo: 'PO-83/84-0001' }
    renderAt('/purchase-orders/11/7')
    expect(await screen.findByRole('button', { name: 'Close (nothing more coming)' })).toBeTruthy()
    expect(screen.queryByRole('button', { name: 'Cancel order' })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Place order' })).toBeNull()
  })

  it('shows what is wrong, per line and for the header', async () => {
    actionReply = () => json(422, { code: 'PROCUREMENT_RULES_VIOLATED', title: 'x', status: 422,
      violations: ['SUPPLIER_INACTIVE', 'PACK_NOT_PURCHASABLE'],
      lines: [{ line: 0, code: 'SUPPLIER_INACTIVE' }, { line: 1, code: 'PACK_NOT_PURCHASABLE' }] })
    renderAt('/purchase-orders/11/7')
    fireEvent.click(await screen.findByRole('button', { name: 'Place order' }))
    fireEvent.click(await screen.findByRole('button', { name: 'OK' }))
    expect(await screen.findByText('That supplier is inactive.')).toBeTruthy()
    expect(screen.getByText('Line 1: That pack cannot be purchased.')).toBeTruthy()
  })

  it('readers see the order but no actions', async () => {
    permissions = { 'procurement.read': ANY }
    renderAt('/purchase-orders/11/7')
    await screen.findByText(/Paracetamol 500/)
    expect(screen.queryByRole('button', { name: 'Place order' })).toBeNull()
  })

  it('edits a draft and saves with its version, showing the net live', async () => {
    renderAt('/purchase-orders/11/7/edit')
    const qty = (await screen.findAllByLabelText('Qty'))[0]
    fireEvent.change(qty, { target: { value: '9' } })
    fireEvent.change(screen.getAllByLabelText('Disc. %')[0], { target: { value: '10' } })
    expect(await screen.findByText(/2,025\.00/)).toBeTruthy()                                  // 9 × 250 − 10%
    fireEvent.click(screen.getByRole('button', { name: 'Save draft' }))
    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0].method).toBe('PUT')
    expect(sent[0].body).toMatchObject({ version: 2, supplierId: 3,
      lines: [{ productId: 5, packUnitId: 51, qty: 9, rate: 250, discountPercent: 10 }] })
  })
})