import { fireEvent, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { ProductsPage } from './ProductsPage'

const fetchMock = vi.fn()
const COMPANY = [{ level: 'COMPANY', id: 1 }]

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const request = input instanceof Request ? input : new Request(String(input))
    const url = new URL(request.url, 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') {
      return json(200, { userId: 1, username: 'c', displayName: 'C', mustChangePassword: false, permissions: { 'catalog.read': COMPANY } })
    }
    if (url.pathname === '/api/v1/catalog/products') {
      return json(200, { items: [{ id: 7, code: 'CET-500', name: 'Cetamol 500', kind: 'MEDICINE', prescriptionRequired: true,
        controlledClass: 'NONE', active: true }], page: 0, size: 20, total: 1 })
    }
    if (url.pathname === '/api/v1/catalog/categories') return json(200, [])
    if (url.pathname === '/api/v1/catalog/barcodes/8901234567890') {
      return json(200, { barcode: '8901234567890', productId: 7, productCode: 'CET-500', productName: 'Cetamol 500',
        packName: 'Box', packBaseQty: 100, baseUnitCode: 'TABLET', saleable: true })
    }
    if (url.pathname.startsWith('/api/v1/catalog/barcodes/')) {
      return json(404, { status: 404, code: 'BARCODE_NOT_FOUND', title: 'Not found' })
    }
    return json(404, {})
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

const renderPage = () => renderWithProviders(<MemoryRouter><ProductsPage /></MemoryRouter>)

describe('ProductsPage', () => {
  it('lists products with their Rx flag, and hides New for readers', async () => {
    renderPage()
    expect(await screen.findByText('CET-500')).toBeTruthy()
    expect(screen.getByText('Rx')).toBeTruthy()
    expect(screen.queryByRole('button', { name: 'New product' })).toBeNull()
  })

  it('a scanned barcode shows the exact pack, an unknown one says so', async () => {
    renderPage()
    const box = await screen.findByPlaceholderText('Scan or type a barcode')
    const scan = (code: string) => {
      fireEvent.change(box, { target: { value: code } })
      fireEvent.click(box.closest('.ant-input-search')!.querySelector('button.ant-input-search-btn')!)
    }

    scan('8901234567890')
    expect(await screen.findByText('Box = 100 TABLET')).toBeTruthy()
    expect(screen.getByText('Can be sold')).toBeTruthy()

    scan('1111')
    expect(await screen.findByText('No product has this barcode.')).toBeTruthy()
    expect(screen.queryByText('Can be sold')).toBeNull()
  })
})
