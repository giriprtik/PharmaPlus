import { fireEvent, screen, waitFor } from '@testing-library/react'
import { MemoryRouter, Route, Routes } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { StockDocumentPage } from './StockDocumentPage'

const fetchMock = vi.fn()
const COMPANY = [{ level: 'COMPANY', id: 1 }]
const DOC = {
  id: 7, type: 'ADJUSTMENT', docNo: 'SA-83/84-0001', status: 'SUBMITTED', locationId: 11, note: null,
  createdBy: 'ram', createdAt: '2026-12-09T05:00:00Z', submittedBy: 'ram', submittedAt: '2026-12-09T05:05:00Z',
  decidedBy: null, decidedAt: null, rejectReason: null, version: 3,
  lines: [{ lineNo: 1, productId: 5, productCode: 'PCM500', productName: 'Paracetamol 500', batchId: 1, batchNo: 'B1',
    mfgDate: null, expiryDate: '2028-01-31', direction: 'OUT', qty: 3, reason: 'DAMAGED', note: null }],
}

let username: string
let permissions: Record<string, unknown>
let postReply: () => Response
let posted: unknown[]

beforeEach(() => {
  username = 'sita'
  permissions = { 'inventory.read': COMPANY, 'inventory.adjust': COMPANY }
  posted = []
  postReply = () => json(200, { ...DOC, status: 'POSTED', decidedBy: 'sita', version: 5 })
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const request = input instanceof Request ? input : new Request(String(input))
    const url = new URL(request.url, 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') {
      return json(200, { userId: 1, username, displayName: username, mustChangePassword: false, permissions })
    }
    if (url.pathname === '/api/v1/inventory/locations/11/documents/7') return json(200, DOC)
    if (url.pathname === '/api/v1/inventory/locations/11/documents/7/post') {
      posted.push(await request.json())
      return postReply()
    }
    return json(404, { code: 'NOT_FOUND' })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

const renderDoc = () => renderWithProviders(
  <MemoryRouter initialEntries={['/stock/11/documents/7']}>
    <Routes><Route path="/stock/:locationId/documents/:documentId" element={<StockDocumentPage />} /></Routes>
  </MemoryRouter>)

describe('StockDocumentPage', () => {
  it('lets another person approve a submitted adjustment, sending the version they saw', async () => {
    renderDoc()
    expect(await screen.findByText(/Paracetamol 500/)).toBeTruthy()
    fireEvent.click(await screen.findByRole('button', { name: 'Approve and post' }))
    fireEvent.click(await screen.findByRole('button', { name: 'OK' }))
    await waitFor(() => expect(posted).toEqual([{ version: 3 }]))
  })

  it('shows the submitter a waiting note instead of approve', async () => {
    username = 'RAM'                                     // same person, different case
    renderDoc()
    expect(await screen.findByText(/Waiting for another person/)).toBeTruthy()
    expect(screen.queryByRole('button', { name: 'Approve and post' })).toBeNull()
  })

  it('shows what is wrong on which line when posting is refused', async () => {
    postReply = () => json(422, { code: 'INVENTORY_RULES_VIOLATED', title: 'x', status: 422,
      violations: ['REASON_DIRECTION_MISMATCH'], lines: [{ line: 1, code: 'REASON_DIRECTION_MISMATCH' }] })
    renderDoc()
    fireEvent.click(await screen.findByRole('button', { name: 'Approve and post' }))
    fireEvent.click(await screen.findByRole('button', { name: 'OK' }))
    expect(await screen.findByText('Line 1: That reason does not fit the direction.')).toBeTruthy()
  })

  it('shows no actions to someone who can only read', async () => {
    permissions = { 'inventory.read': COMPANY }
    renderDoc()
    await screen.findByText(/Paracetamol 500/)
    expect(screen.queryByRole('button', { name: 'Approve and post' })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Cancel document' })).toBeNull()
  })
})