import { fireEvent, screen, waitFor } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { SuppliersPage } from './SuppliersPage'

const fetchMock = vi.fn()
const ANY = [{ level: 'BRANCH', id: 2 }]
const HIMAL = { id: 1, code: 'HIMAL', name: 'Himal Pharma', panVatNo: '301234567', ddaLicenseNo: null, address: null,
  phone: '01-4412345', email: null, contactPerson: 'Ram', active: true, version: 0 }

let permissions: Record<string, unknown>
let created: unknown[]
let createReply: () => Response

beforeEach(() => {
  permissions = { 'procurement.read': ANY, 'procurement.supplier.manage': ANY }
  created = []
  createReply = () => json(201, { ...HIMAL, id: 2, code: 'SAGAR', name: 'Sagar Meds' })
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const request = input instanceof Request ? input : new Request(String(input))
    const url = new URL(request.url, 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') {
      return json(200, { userId: 1, username: 'u', displayName: 'U', mustChangePassword: false, permissions })
    }
    if (url.pathname === '/api/v1/procurement/suppliers' && request.method === 'GET') {
      return json(200, { items: [HIMAL], page: 0, size: 20, total: 1 })
    }
    if (url.pathname === '/api/v1/procurement/suppliers' && request.method === 'POST') {
      created.push(await request.json())
      return createReply()
    }
    return json(404, { code: 'NOT_FOUND' })
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

const fill = (label: string, value: string) => fireEvent.change(screen.getByLabelText(label), { target: { value } })

describe('SuppliersPage', () => {
  it('lists suppliers with PAN and contact', async () => {
    renderWithProviders(<SuppliersPage />)
    expect(await screen.findByText('Himal Pharma')).toBeTruthy()
    expect(screen.getByText('301234567')).toBeTruthy()
    expect(screen.getByText(/Ram/)).toBeTruthy()
  })

  it('creates a supplier', async () => {
    renderWithProviders(<SuppliersPage />)
    fireEvent.click(await screen.findByRole('button', { name: 'New supplier' }))
    fill('Code', 'sagar')
    fill('Name', 'Sagar Meds')
    fill('PAN / VAT no.', '301 234 568')
    fireEvent.click(screen.getByRole('button', { name: 'Save' }))
    await waitFor(() => expect(created).toHaveLength(1))
    expect(created[0]).toMatchObject({ code: 'sagar', name: 'Sagar Meds', panVatNo: '301 234 568' })   // server normalises
  })

  it('marks the field the server rejects', async () => {
    createReply = () => json(409, { code: 'DUPLICATE_PAN', title: 'x', status: 409, field: 'panVatNo' })
    renderWithProviders(<SuppliersPage />)
    fireEvent.click(await screen.findByRole('button', { name: 'New supplier' }))
    fill('Code', 'x1')
    fill('Name', 'X')
    fill('PAN / VAT no.', '301234567')
    fireEvent.click(screen.getByRole('button', { name: 'Save' }))
    expect((await screen.findAllByText('This PAN / VAT number is already registered.')).length).toBeGreaterThan(0)
  })

  it('readers see no editing buttons', async () => {
    permissions = { 'procurement.read': ANY }
    renderWithProviders(<SuppliersPage />)
    await screen.findByText('Himal Pharma')
    expect(screen.queryByRole('button', { name: 'New supplier' })).toBeNull()
    expect(screen.queryByRole('button', { name: 'Edit supplier' })).toBeNull()
  })
})