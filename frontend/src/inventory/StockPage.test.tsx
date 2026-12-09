import { fireEvent, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { StockPage } from './StockPage'

const fetchMock = vi.fn()
const LOCATIONS = [
  { id: 11, code: 'SHOP1', name: 'Front shop', type: 'RETAIL_STORE', branchId: 2, branchName: 'Main', companyId: 1, companyName: 'Acme' },
  { id: 12, code: 'WH1', name: 'Warehouse', type: 'WAREHOUSE', branchId: 2, branchName: 'Main', companyId: 1, companyName: 'Acme' },
]
const PAGE = (items: unknown[]) => ({ items, page: 0, size: 20, total: items.length })
const STOCK = PAGE([{ productId: 5, productCode: 'PCM500', productName: 'Paracetamol 500', localName: null, baseUnitCode: 'TABLET',
  onHand: 38, available: 38, batchCount: 3, nearestExpiry: '2020-01-31', expiryState: 'EXPIRED' }])
const BATCHES = [
  { batchId: 1, batchNo: 'GONE', autoNumber: false, mfgDate: null, expiryDate: '2020-01-31', expiryState: 'EXPIRED', status: 'ACTIVE', onHand: 2, available: 2 },
  { batchId: 2, batchNo: 'LATER', autoNumber: false, mfgDate: null, expiryDate: '2028-12-31', expiryState: 'OK', status: 'ACTIVE', onHand: 36, available: 36 },
]
const CARD = PAGE([{ id: 9, at: '2026-12-09T05:00:00Z', by: 'ram', type: 'ISSUE', batchNo: 'LATER', qtyIn: 0, qtyOut: 4,
  batchBalanceAfter: 36, docType: 'TEST', docId: null, reason: 'sold' }])

let locations: unknown[]
let requested: string[]

beforeEach(() => {
  locations = LOCATIONS
  requested = []
  localStorage.clear()
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const request = input instanceof Request ? input : new Request(String(input))
    const url = new URL(request.url, 'http://localhost')
    requested.push(url.pathname)
    if (url.pathname === '/api/v1/auth/me') {
      return json(200, { userId: 1, username: 'u', displayName: 'U', mustChangePassword: false,
        permissions: { 'inventory.read': [{ level: 'COMPANY', id: 1 }] } })
    }
    if (url.pathname === '/api/v1/inventory/locations') return json(200, locations)
    if (url.pathname.endsWith('/stock')) return json(200, STOCK)
    if (url.pathname.endsWith('/near-expiry')) return json(200, PAGE([]))
    if (url.pathname.endsWith('/batches')) return json(200, BATCHES)
    if (url.pathname.endsWith('/card')) return json(200, CARD)
    return json(404, { code: 'NOT_FOUND' })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

describe('StockPage', () => {
  it('shows stock at the first allowed location', async () => {
    renderWithProviders(<StockPage />)
    expect(await screen.findByText('Paracetamol 500')).toBeTruthy()
    expect(screen.getByText('Expired')).toBeTruthy()
    expect(requested).toContain('/api/v1/inventory/locations/11/stock')
  })

  it('uses the remembered location while it is still allowed', async () => {
    localStorage.setItem('pharmaplus.inventory.locationId', '12')
    renderWithProviders(<StockPage />)
    await screen.findByText('Paracetamol 500')
    expect(requested).toContain('/api/v1/inventory/locations/12/stock')
    expect(requested).not.toContain('/api/v1/inventory/locations/11/stock')
  })

  it('ignores a remembered location the user no longer has', async () => {
    localStorage.setItem('pharmaplus.inventory.locationId', '999')
    renderWithProviders(<StockPage />)
    await screen.findByText('Paracetamol 500')
    expect(requested).toContain('/api/v1/inventory/locations/11/stock')
    expect(requested.some((p) => p.includes('/locations/999/'))).toBe(false)
  })

  it('opens batches (FEFO order) and the stock card for a product', async () => {
    renderWithProviders(<StockPage />)
    fireEvent.click(await screen.findByText('Paracetamol 500'))
    const drawer = await screen.findByRole('dialog')
    expect(await within(drawer).findByText('GONE')).toBeTruthy()
    const rows = within(drawer).getAllByRole('row').map((r) => r.textContent ?? '')
    expect(rows.findIndex((r) => r.includes('GONE'))).toBeLessThan(rows.findIndex((r) => r.includes('LATER') && r.includes('36') && !r.includes('sold')))
    expect(await within(drawer).findByText(/sold/)).toBeTruthy()
  })

  it('says so when the user has no locations', async () => {
    locations = []
    renderWithProviders(<StockPage />)
    expect(await screen.findByText('You have no locations to view stock at.')).toBeTruthy()
  })
})