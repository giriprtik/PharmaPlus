import { fireEvent, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { StockDocumentEditPage } from './StockDocumentEditPage'

const fetchMock = vi.fn()
const COMPANY = [{ level: 'COMPANY', id: 1 }]
const DRAFT = {
  id: 7, type: 'ADJUSTMENT', docNo: null, status: 'DRAFT', locationId: 11, note: null, createdBy: 'ram',
  createdAt: '2026-12-09T05:00:00Z', submittedBy: null, submittedAt: null, decidedBy: null, decidedAt: null,
  rejectReason: null, version: 2,
  lines: [{ lineNo: 1, productId: 5, productCode: 'PCM500', productName: 'Paracetamol 500', batchId: 1, batchNo: 'B1',
    mfgDate: null, expiryDate: '2028-01-31', direction: 'OUT', qty: 3, reason: 'DAMAGED', note: null }],
}
const BATCHES = [{ batchId: 1, batchNo: 'B1', autoNumber: false, mfgDate: null, expiryDate: '2028-01-31',
  expiryState: 'OK', status: 'ACTIVE', onHand: 10, available: 10 }]

let sent: { method: string; body: unknown }[]
let saveReply: () => Response

beforeEach(() => {
  sent = []
  saveReply = () => json(200, { ...DRAFT, id: 9 })
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const request = input instanceof Request ? input : new Request(String(input))
    const url = new URL(request.url, 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') {
      return json(200, { userId: 1, username: 'ram', displayName: 'Ram', mustChangePassword: false,
        permissions: { 'inventory.read': COMPANY, 'inventory.adjust': COMPANY, 'catalog.read': COMPANY } })
    }
    if (url.pathname === '/api/v1/catalog/products') return json(200, { items: [], page: 0, size: 20, total: 0 })
    if (url.pathname === '/api/v1/inventory/locations/11/products/5/batches') return json(200, BATCHES)
    if (url.pathname === '/api/v1/inventory/locations/11/documents/7' && request.method === 'GET') return json(200, DRAFT)
    if (url.pathname.startsWith('/api/v1/inventory/locations/11/documents') && request.method !== 'GET') {
      sent.push({ method: request.method, body: await request.json() })
      return saveReply()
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
      <Route path="/stock/:locationId/documents/new" element={<StockDocumentEditPage />} />
      <Route path="/stock/:locationId/documents/:documentId/edit" element={<StockDocumentEditPage />} />
      <Route path="/stock/:locationId/documents/:documentId" element={<div>detail page</div>} />
    </Routes>
  </MemoryRouter>)

describe('StockDocumentEditPage', () => {
  it('edits a draft adjustment and saves with the version it loaded', async () => {
    renderAt('/stock/11/documents/7/edit')
    const qty = (await screen.findAllByLabelText('Quantity'))[0]
    fireEvent.change(qty, { target: { value: '5' } })
    fireEvent.click(screen.getByRole('button', { name: 'Save draft' }))

    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0].method).toBe('PUT')
    expect(sent[0].body).toMatchObject({ version: 2,
      lines: [{ productId: 5, batchId: 1, direction: 'OUT', qty: 5, reason: 'DAMAGED' }] })
    expect((sent[0].body as { lines: Record<string, unknown>[] }).lines[0]).not.toHaveProperty('batchNo')
    expect(await screen.findByText('detail page')).toBeTruthy()
  })

  it('offers only reasons that fit the direction', async () => {
    renderAt('/stock/11/documents/7/edit')
    fireEvent.mouseDown((await screen.findAllByRole('combobox', { name: 'Reason' }))[0])
    expect(await screen.findByTitle('Theft')).toBeTruthy()          // OUT reasons
    expect(screen.queryByTitle('Found')).toBeNull()                   // IN only
  })

  it('shows the server problem on the right line', async () => {
    saveReply = () => json(422, { code: 'INVENTORY_RULES_VIOLATED', title: 'x', status: 422,
      violations: ['BATCH_NOT_FOR_PRODUCT'], lines: [{ line: 1, code: 'BATCH_NOT_FOR_PRODUCT' }] })
    renderAt('/stock/11/documents/7/edit')
    fireEvent.click(await screen.findByRole('button', { name: 'Save draft' }))
    expect(await screen.findByText('Line 1: That batch belongs to another product.')).toBeTruthy()
  })

  it('builds a new opening document with batch details and extra lines', async () => {
    saveReply = () => json(422, { code: 'INVENTORY_RULES_VIOLATED', title: 'x', status: 422,
      violations: ['PRODUCT_REQUIRED'], lines: [{ line: 1, code: 'PRODUCT_REQUIRED' }] })
    renderAt('/stock/11/documents/new?type=OPENING')
    fireEvent.change(await screen.findByLabelText('Batch number'), { target: { value: 'b1' } })
    fireEvent.change(screen.getByLabelText('Expiry date'), { target: { value: '2028-01-31' } })
    fireEvent.change(screen.getByLabelText('Quantity'), { target: { value: '10' } })
    fireEvent.click(screen.getByRole('button', { name: 'Add line' }))
    expect(screen.getAllByLabelText('Quantity')).toHaveLength(2)
    fireEvent.click(screen.getByRole('button', { name: 'Save draft' }))

    await waitFor(() => expect(sent).toHaveLength(1))
    expect(sent[0].method).toBe('POST')
    expect(sent[0].body).toMatchObject({ type: 'OPENING',
      lines: [{ batchNo: 'b1', expiryDate: '2028-01-31', direction: 'IN', qty: 10 }, { direction: 'IN' }] })
    expect(await screen.findByText('Line 1: Choose a product.')).toBeTruthy()
  })
})