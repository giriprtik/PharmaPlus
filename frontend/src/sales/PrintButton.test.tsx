import { fireEvent, screen } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { PrintButton } from './PrintButton'

const fetchMock = vi.fn()
const printSpy = vi.fn()
const INVOICE = { id: 7, docNo: 'SI-8283-00001', invoiceDate: '2026-12-11', invoiceDateBs: '2083-08-25', issuedAt: '2026-12-11T04:00:00Z',
  cashier: 'ram', locationId: 11, vatRatePercent: 13, amountInWords: 'Rupees Twelve Only', change: 0,
  totals: { gross: 12, discount: 0, taxable: 0, exempt: 12, vat: 0, total: 12 },
  lines: [{ lineNo: 1, productName: 'Paracetamol 500', qty: 4, packName: 'Tablet', unitPrice: 3, batchNo: 'B1', expiryDate: '2028-12-31', netAmount: 12 }],
  payments: [{ method: 'CASH', amount: 12 }],
  seller: { companyName: 'Acme Pharma', panVatNo: '123456789', branchName: 'Main', branchAddress: 'Kathmandu' } }
let copyNo: number

beforeEach(() => {
  copyNo = 2
  fetchMock.mockReset()
  printSpy.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  vi.stubGlobal('print', printSpy)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const request = input instanceof Request ? input : new Request(String(input))
    const url = new URL(request.url, 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') {
      return json(200, { userId: 1, username: 'u', displayName: 'U', mustChangePassword: false, permissions: {} })
    }
    if (url.pathname === '/api/v1/sales/locations/11/invoices/7/print' && request.method === 'POST') {
      return json(200, { copyNo, original: copyNo === 1, printedBy: 'ram', invoice: INVOICE })
    }
    return json(404, { code: 'NOT_FOUND' })
  })
})

afterEach(() => {
  clearCsrfCookie()
  vi.unstubAllGlobals()
})

describe('PrintButton', () => {
  it('records the print, marks a reprint as a copy and opens the print dialog', async () => {
    renderWithProviders(<PrintButton locationId={11} invoiceId={7} />)
    fireEvent.click(screen.getByRole('button', { name: 'Print' }))

    expect(await screen.findByText('COPY 2 — not the original')).toBeTruthy()
    expect(screen.getByText('Rupees Twelve Only')).toBeTruthy()
    expect(screen.getByText(/PAN\/VAT: 123456789/)).toBeTruthy()
    await vi.waitFor(() => expect(printSpy).toHaveBeenCalledTimes(1))
  })

  it('prints the original without a copy mark', async () => {
    copyNo = 1
    renderWithProviders(<PrintButton locationId={11} invoiceId={7} />)
    fireEvent.click(screen.getByRole('button', { name: 'Print' }))

    expect(await screen.findByTestId('invoice-print')).toBeTruthy()
    expect(screen.queryByText(/COPY/)).toBeNull()
  })
})