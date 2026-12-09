import { fireEvent, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { GoodsReceiptEditPage } from './GoodsReceiptEditPage'
import { GoodsReceiptPage } from './GoodsReceiptPage'

const fetchMock = vi.fn()
const ANY = [{ level: 'BRANCH', id: 2 }]
const AMOUNTS = { gross: 1500, discount: 0, net: 1500, vat: 0, total: 1500 }
const RECEIPT = {
  id: 9, docNo: null, status: 'DRAFT', locationId: 11, supplierId: 3, supplierName: 'Himal Pharma', supplierPan: '301234567',
  purchaseOrderId: null, purchaseOrderNo: null, supplierInvoiceNo: 'INV 77', supplierInvoiceDate: '2026-12-09',
  receivedDate: null, vatRatePercent: 13, note: null, createdBy: 'ram', createdAt: '2026-12-09T05:00:00Z', postedBy: null,
  postedAt: null, version: 1, totals: AMOUNTS,
  lines: [{ id: 90, lineNo: 1, purchaseOrderLineId: null, productId: 5, productCode: 'PCM500', productName: 'Paracetamol 500',
    packUnitId: 51, packName: 'Box', packSize: 100, vatable: false, batchNo: 'B1', mfgDate: null, expiryDate: '2030-12-31',
    mrp: 300, qty: 6, freeQty: 0, rate: 250, discountPercent: 0, receivedBaseQty: 600, unitCost: 2.5, batchId: null, amounts: AMOUNTS }],
}
const ORDER = {
  id: 7, docNo: 'PO-83/84-0001', status: 'PARTIAL', locationId: 11, supplierId: 3, supplierName: 'Himal Pharma',
  supplierPan: '301234567', version: 5, vatRatePercent: 13, totals: AMOUNTS,
  lines: [{ id: 70, lineNo: 1, productId: 5, productCode: 'PCM500', productName: 'Paracetamol 500', packUnitId: 51,
    packName: 'Box', packSize: 100, vatable: false, qty: 10, freeQty: 0, rate: 250, discountPercent: 0, receivedQty: 4, amounts: AMOUNTS }],
}

let permissions: Record<string, unknown>
let sent: { path: string; method: string; body: unknown }[]
let actionReply: () => Response

beforeEach(() => {
  permissions = { 'procurement.read': ANY, 'procurement.receive': ANY, 'catalog.read': ANY }
  sent = []
  actionReply = () => json(200, { ...RECEIPT, status: 'POSTED', docNo: 'GRN-83/84-0001', version: 3 })
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const request = input instanceof Request ? input : new Request(String(input))
    const url = new URL(request.url, 'http://localhost')
    const p = url.pathname
    if (p === '/api/v1/auth/me') return json(200, { userId: 1, username: 'ram', displayName: 'Ram', mustChangePassword: false, permissions })
    if (p === '/api/v1/procurement/suppliers' || p === '/api/v1/catalog/products') return json(200, { items: [], page: 0, size: 20, total: 0 })
    if (p === '/api/v1/catalog/products/5') return json(200, { id: 5, packs: [{ id: 51, name: 'Box', baseQty: 100, purchasable: true, active: true }] })
    if (p === '/api/v1/procurement/locations/11/orders') {
      const items = url.searchParams.get('status') === 'PARTIAL' ? [{ id: 7, docNo: 'PO-83/84-0001', status: 'PARTIAL', supplierId: 3, supplierName: 'Himal Pharma', version: 5 }] : []
      return json(200, { items, page: 0, size: 20, total: items.length })
    }
    if (p === '/api/v1/procurement/locations/11/orders/7') return json(200, ORDER)
    if (p === '/api/v1/procurement/locations/11/receipts/9' && request.method === 'GET') return json(200, RECEIPT)
    if (p.startsWith('/api/v1/procurement/locations/11/receipts') && request.method !== 'GET') {
      sent.push({ path: p, method: request.method, body: await request.json() })
      return p.endsWith('/post') || p.endsWith('/cancel') ? actionReply() : json(201, { ...RECEIPT, id: 12 })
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
      <Route path="/goods-receipts/:locationId/new" element={<GoodsReceiptEditPage />} />
      <Route path="/goods-receipts/:locationId/:receiptId" element={<GoodsReceiptPage />} />
    </Routes>
  </MemoryRouter>)

describe('goods receipt screens', () => {
  it('posts a draft with the version it showed', async () => {
    renderAt('/goods-receipts/11/9')
    expect(await screen.findByText(/Paracetamol 500/)).toBeTruthy()
    expect(screen.getByText('2.5000')).toBeTruthy()                                   // cost per tablet, 4 decimals
    fireEvent.click(screen.getByRole('button', { name: 'Post to stock' }))
    fireEvent.click(await screen.findByRole('button', { name: 'OK' }))
    await waitFor(() => expect(sent).toEqual([{ path: '/api/v1/procurement/locations/11/receipts/9/post', method: 'POST', body: { version: 1 } }]))
  })

  it("shows inventory's objection on the right line", async () => {
    actionReply = () => json(422, { code: 'PROCUREMENT_RULES_VIOLATED', title: 'x', status: 422,
      violations: ['MRP_MISMATCH'], lines: [{ line: 1, code: 'MRP_MISMATCH' }] })
    renderAt('/goods-receipts/11/9')
    fireEvent.click(await screen.findByRole('button', { name: 'Post to stock' }))
    fireEvent.click(await screen.findByRole('button', { name: 'OK' }))
    expect(await screen.findByText('Line 1: This batch already has another MRP.')).toBeTruthy()
  })

  it('receiving against an order pre-fills what is still outstanding', async () => {
    renderAt('/goods-receipts/11/new?po=7')
    await waitFor(() => expect((screen.getAllByLabelText('Qty')[0] as HTMLInputElement).value).toBe('6'))   // 10 − 4
    fireEvent.change(screen.getByLabelText("Supplier's invoice no."), { target: { value: 'INV 88' } })
    fireEvent.change(screen.getAllByLabelText('Batch no.')[0], { target: { value: 'B7' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save draft' }))
    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0].body).toMatchObject({ supplierId: 3, purchaseOrderId: 7, supplierInvoiceNo: 'INV 88',
      lines: [{ purchaseOrderLineId: 70, productId: 5, packUnitId: 51, batchNo: 'B7', qty: 6, rate: 250 }] })
  })

  it('readers see the receipt but cannot post it', async () => {
    permissions = { 'procurement.read': ANY }
    renderAt('/goods-receipts/11/9')
    await screen.findByText(/Paracetamol 500/)
    expect(screen.queryByRole('button', { name: 'Post to stock' })).toBeNull()
  })
})