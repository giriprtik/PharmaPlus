import { fireEvent, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { ReturnPage } from './ReturnPage'

const fetchMock = vi.fn()
const RETURNABLE = { invoiceId: 7, invoiceDocNo: 'SI-8283-00001', invoiceDate: '2026-12-11', windowDays: 7, withinWindow: true,
  quarantineAvailable: true, refundable: [{ method: 'CASH', amount: 9 }], returns: [],
  lines: [{ invoiceLineId: 70, lineNo: 1, productId: 5, productName: 'Paracetamol 500', packName: 'Tablet', batchNo: 'B1',
    expiryDate: '2028-12-31', expired: false, qtySold: 3, qtyReturned: 0, qtyReturnable: 3, prescriptionRequired: false, controlled: false }] }
const QUOTE = { lines: [], totals: { gross: 3, discount: 0, taxable: 0, exempt: 3, vat: 0, total: 3 }, approvalRequired: false,
  proposedRefunds: [{ method: 'CASH', amount: 3 }], problems: [], shortages: [] }
let returnBodies: Record<string, unknown>[]

beforeEach(() => {
  returnBodies = []
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const request = input instanceof Request ? input : new Request(String(input))
    const url = new URL(request.url, 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') {
      return json(200, { userId: 1, username: 'u', displayName: 'U', mustChangePassword: false,
        permissions: { 'sales.return': [{ level: 'LOCATION', id: 11 }] } })
    }
    if (url.pathname === '/api/v1/sales/locations/11/invoices/7/returnable') return json(200, RETURNABLE)
    if (url.pathname === '/api/v1/sales/locations/11/returns/quote') return json(200, QUOTE)
    if (url.pathname === '/api/v1/sales/locations/11/returns') {
      returnBodies.push(await request.clone().json())
      return json(201, { id: 99, docNo: 'CN-8283-00001' })
    }
    return json(404, { code: 'NOT_FOUND' })
  })
})

afterEach(() => {
  clearCsrfCookie()
  vi.unstubAllGlobals()
})

describe('ReturnPage', () => {
  it('picks a quantity, shows the server refund, and issues the credit note', async () => {
    renderWithProviders(
      <MemoryRouter initialEntries={['/sales/invoices/11/7/return']}>
        <Routes>
          <Route path="/sales/invoices/:locationId/:invoiceId/return" element={<ReturnPage />} />
          <Route path="/sales/returns/:locationId/:returnId" element={<div>credit note page</div>} />
        </Routes>
      </MemoryRouter>)

    expect(await screen.findByText('Paracetamol 500')).toBeTruthy()
    fireEvent.change(screen.getByLabelText('Return qty'), { target: { value: '1' } })
    fireEvent.blur(screen.getByLabelText('Return qty'))
    fireEvent.change(screen.getByLabelText('Reason for return'), { target: { value: 'wrong item' } })

    const issue = screen.getByRole('button', { name: 'Issue credit note' })
    await waitFor(() => expect((issue as HTMLButtonElement).disabled).toBe(false))
    fireEvent.click(issue)

    expect(await screen.findByText('credit note page')).toBeTruthy()
    expect(returnBodies[0]).toMatchObject({ invoiceId: 7, reason: 'wrong item',
      lines: [{ invoiceLineId: 70, qty: 1, destination: 'RESTOCK' }], refunds: [{ method: 'CASH', amount: 3 }] })
  })
})