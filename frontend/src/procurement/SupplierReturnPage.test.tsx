import { fireEvent, screen } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { SupplierReturnPage } from './SupplierReturnPage'

const fetchMock = vi.fn()
const DRAFT = { id: 5, docNo: null, status: 'DRAFT', locationId: 11, goodsReceiptId: 3, goodsReceiptDocNo: 'GRN-8283-0001',
  supplierId: 2, supplierName: 'Himal Pharma', reason: 'Expired', totalAmount: null, createdBy: 'ram', version: 0,
  lines: [{ id: 50, lineNo: 1, goodsReceiptLineId: 30, productId: 9, productName: 'Paracetamol 500', packName: 'Box',
    batchNo: 'B1', expiryDate: '2026-11-30', qty: 1, baseQty: 100, unitCost: 2, amount: 200, fromLocationId: 11, fromLocationName: 'Store' }] }
let postResponse: Response

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  postResponse = json(200, { ...DRAFT, status: 'POSTED', docNo: 'PR-8283-0001', totalAmount: 200, postedBy: 'sita', version: 1 })
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const request = input instanceof Request ? input : new Request(String(input))
    const url = new URL(request.url, 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') {
      return json(200, { userId: 1, username: 'sita', displayName: 'Sita', mustChangePassword: false,
        permissions: { 'procurement.read': [{ level: 'LOCATION', id: 11 }], 'procurement.return': [{ level: 'LOCATION', id: 11 }] } })
    }
    if (url.pathname === '/api/v1/procurement/locations/11/supplier-returns/5') return json(200, DRAFT)
    if (url.pathname === '/api/v1/procurement/locations/11/supplier-returns/5/post') return postResponse
    return json(404, { code: 'NOT_FOUND' })
  })
})

afterEach(() => {
  clearCsrfCookie()
  vi.unstubAllGlobals()
})

function renderPage() {
  renderWithProviders(
    <MemoryRouter initialEntries={['/supplier-returns/11/5']}>
      <Routes><Route path="/supplier-returns/:locationId/:returnId" element={<SupplierReturnPage />} /></Routes>
    </MemoryRouter>)
}

describe('SupplierReturnPage', () => {
  it('explains the two-person rule when the preparer tries to post', async () => {
    postResponse = json(422, { code: 'SUPPLIER_RETURN_RULES_VIOLATED', violations: ['POSTER_IS_DRAFTER'],
      lines: [{ line: 0, code: 'POSTER_IS_DRAFTER' }], shortages: [] })
    renderPage()
    expect(await screen.findByText('Prepared by ram. Another person with return rights must post it.')).toBeTruthy()
    fireEvent.click(screen.getByRole('button', { name: 'Post' }))
    expect(await screen.findByText('Someone other than the person who prepared this return must post it.')).toBeTruthy()
  })

  it('posts a draft prepared by someone else', async () => {
    renderPage()
    fireEvent.click(await screen.findByRole('button', { name: 'Post' }))
    await vi.waitFor(() => expect(fetchMock.mock.calls.some(([i]) =>
      String(i instanceof Request ? i.url : i).endsWith('/supplier-returns/5/post'))).toBe(true))
  })
})