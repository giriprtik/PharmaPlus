import { fireEvent, screen, within } from '@testing-library/react'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { NumberingPage } from './NumberingPage'

const fetchMock = vi.fn()
const SERIES = [
  { id: 1, companyId: 7, docType: 'SALES_INVOICE', pattern: 'SI-{FY_SHORT}-{SEQ}', seqWidth: 6, fiscalYear: '2083/84',
    nextNumber: 'SI-83/84-000042', issuedThisYear: 41, inUse: true, version: 0 },
  { id: 2, companyId: 7, branchId: 3, branchName: 'Kathmandu Pharma / Thamel', docType: 'SALES_RETURN',
    pattern: 'CN-{FY_SHORT}-{SEQ}', seqWidth: 5, fiscalYear: '2083/84', nextNumber: 'CN-83/84-00001',
    issuedThisYear: 0, inUse: false, version: 0 },
]

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
  fetchMock.mockImplementation(async (input: RequestInfo | URL) => {
    const url = new URL(input instanceof Request ? input.url : String(input), 'http://localhost')
    if (url.pathname === '/api/v1/auth/me') {
      return json(200, { userId: 1, username: 'owner', displayName: 'Owner', mustChangePassword: false,
        permissions: { 'platform.numbering.manage': [{ level: 'COMPANY', id: 7 }] } })
    }
    if (url.pathname === '/api/v1/companies/7') return json(200, { id: 7, code: 'KTM', name: 'Kathmandu Pharma' })
    if (url.pathname === '/api/v1/numbering/companies/7/series') return json(200, SERIES)
    if (url.pathname === '/api/v1/calendar/today') return json(200, { fiscalYear: '2083/84' })
    return json(200, [])
  })
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

const render = () => renderWithProviders(<MemoryRouter initialEntries={['/numbering']}><NumberingPage /></MemoryRouter>)

describe('NumberingPage', () => {
  it('picks the only company and shows its series, with editing locked once in use', async () => {
    render()

    expect(await screen.findByText('SI-83/84-000042')).toBeTruthy()
    expect(screen.getByText('Whole company')).toBeTruthy()
    expect(screen.getByText('Kathmandu Pharma / Thamel')).toBeTruthy()
    const [invoiceEdit, returnEdit] = screen.getAllByRole('button', { name: 'Edit' })
    expect(invoiceEdit.hasAttribute('disabled')).toBe(true)
    expect(returnEdit.hasAttribute('disabled')).toBe(false)
  })

  it('checks the pattern as you type and previews this year\'s first number', async () => {
    render()
    fireEvent.click((await screen.findAllByRole('button', { name: 'Edit' }))[1])
    const dialog = await screen.findByRole('dialog')
    const pattern = within(dialog).getByLabelText('Pattern')

    fireEvent.change(pattern, { target: { value: 'CN-{SEQ}' } })
    expect(await within(dialog).findByText(/so numbers don’t repeat across years/)).toBeTruthy()

    fireEvent.change(pattern, { target: { value: 'cr-{fy}-{seq}' } })                 // typed lowercase
    expect(await within(dialog).findByText('First number this year: CR-2083/84-00001')).toBeTruthy()
  })
})