import { fireEvent, screen, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { PosPage } from './PosPage'

const fetchMock = vi.fn()
const LOCATIONS = [
  { id: 11, code: 'SHOP1', name: 'Front shop', type: 'RETAIL_STORE', branchId: 2, branchName: 'Main', companyId: 1, companyName: 'Acme', allowsSale: true },
  { id: 12, code: 'WH1', name: 'Warehouse', type: 'WAREHOUSE', branchId: 2, branchName: 'Main', companyId: 1, companyName: 'Acme', allowsSale: false },
]
const PRODUCT = { id: 5, code: 'PCM500', name: 'Paracetamol 500',
  packs: [{ id: 70, name: 'Tablet', baseQty: 1, base: true, sellable: true, purchasable: false, defaultSale: true, defaultPurchase: false, active: true, barcodes: [] }] }
const QUOTE = {
  lines: [{ lineNo: 1, cartLine: 1, productId: 5, productCode: 'PCM500', productName: 'Paracetamol 500', packUnitId: 70,
    packName: 'Tablet', packSize: 1, batchId: 1, batchNo: 'B1', expiryDate: '2028-12-31', qty: 1, baseQty: 1, unitPrice: 3,
    grossAmount: 3, discountPercent: 0, discountAmount: 0, vatable: false, vatAmount: 0, netAmount: 3, prescriptionRequired: false }],
  totals: { gross: 3, discount: 0, taxable: 0, exempt: 3, vat: 0, total: 3 }, vatRatePercent: 13,
  prescriberRequired: false, discountOverrideRequired: false, belowCostOverrideRequired: false, problems: [], shortages: [],
}
const INVOICE = { id: 1, docNo: 'SI-8283-00001', totals: QUOTE.totals, change: 0, lines: QUOTE.lines, payments: [] }

let invoiceResponses: Response[]
let invoiceBodies: Record<string, unknown>[]
let overrideBodies: Record<string, unknown>[]

beforeEach(() => {
  invoiceResponses = []
  invoiceBodies = []
  overrideBodies = []
  localStorage.clear()
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const request = input instanceof Request ? input : new Request(String(input))
    const url = new URL(request.url, 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') {
      return json(200, { userId: 1, username: 'u', displayName: 'U', mustChangePassword: false, permissions: {
        'sales.sell': [{ level: 'LOCATION', id: 11 }], 'inventory.read': [{ level: 'LOCATION', id: 11 }],
        'catalog.read': [{ level: 'GLOBAL', id: null }] } })
    }
    if (url.pathname === '/api/v1/inventory/locations') return json(200, LOCATIONS)
    if (url.pathname.includes('barcode')) {
      return json(200, { barcode: '8901', productId: 5, productCode: 'PCM500', productName: 'Paracetamol 500', packId: 70, saleable: true })
    }
    if (url.pathname === '/api/v1/catalog/products/5') return json(200, PRODUCT)
    if (url.pathname === '/api/v1/catalog/products') return json(200, { items: [], page: 0, size: 20, total: 0 })
    if (url.pathname === '/api/v1/sales/locations/11/quote') return json(200, QUOTE)
    if (url.pathname === '/api/v1/sales/locations/11/invoices') {
      invoiceBodies.push(await request.clone().json())
      return invoiceResponses.shift() ?? json(201, INVOICE)
    }
    if (url.pathname === '/api/v1/overrides') {
      overrideBodies.push(await request.clone().json())
      return json(201, { approvalToken: 'tok-123' })
    }
    return json(404, { code: 'NOT_FOUND' })
  })
})

afterEach(() => {
  clearCsrfCookie()
  vi.unstubAllGlobals()
})

async function scanAndPay() {
  renderWithProviders(<PosPage />)
  expect(await screen.findByText('Front shop · Main')).toBeTruthy()          // the warehouse can't sell, so it isn't offered
  const scan = screen.getByLabelText('Scan barcode, then Enter')
  fireEvent.change(scan, { target: { value: '8901' } })
  fireEvent.keyDown(scan, { key: 'Enter', code: 'Enter', keyCode: 13, charCode: 13 })
  expect(await screen.findByText('B1 (2028-12-31) × 1 Tablet')).toBeTruthy()  // the server's batch split, under the row
  const pay = screen.getByRole('button', { name: 'Pay (F9)' })
  await waitFor(() => expect((pay as HTMLButtonElement).disabled).toBe(false))
  fireEvent.click(pay)
  fireEvent.click(await screen.findByRole('button', { name: 'Complete sale' }))
}

describe('PosPage', () => {
  it('scans, shows the server quote, takes cash and shows the issued invoice', async () => {
    await scanAndPay()

    expect(await screen.findByText('Invoice SI-8283-00001 issued')).toBeTruthy()
    expect(invoiceBodies).toHaveLength(1)
    expect(invoiceBodies[0]).toMatchObject({ lines: [{ productId: 5, packUnitId: 70, qty: 1 }],
      payments: [{ method: 'CASH', amount: 3 }] })
  })

  it('asks a supervisor when an override is required, then completes the same cart with the token', async () => {
    invoiceResponses.push(json(403, { code: 'OVERRIDE_REQUIRED', action: 'DISCOUNT_ABOVE_LIMIT' }))
    await scanAndPay()

    expect(await screen.findByText('The discount is above the allowed limit.')).toBeTruthy()
    fireEvent.change(screen.getByLabelText('Supervisor username'), { target: { value: 'sup' } })
    fireEvent.change(screen.getByLabelText('Supervisor password'), { target: { value: 'pw' } })
    fireEvent.change(screen.getByLabelText('Reason'), { target: { value: 'regular' } })
    fireEvent.click(screen.getByRole('button', { name: 'Approve' }))

    expect(await screen.findByText('Invoice SI-8283-00001 issued')).toBeTruthy()
    expect(overrideBodies[0]).toMatchObject({ action: 'DISCOUNT_ABOVE_LIMIT', locationId: 11,
      targetRef: `SALE:${invoiceBodies[0].clientRef as string}` })
    expect(invoiceBodies).toHaveLength(2)
    expect(invoiceBodies[1].clientRef).toBe(invoiceBodies[0].clientRef)        // same cart → can't sell twice
    expect(invoiceBodies[1].discountOverrideToken).toBe('tok-123')
  })
})