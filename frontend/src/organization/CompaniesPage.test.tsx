import { screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { MemoryRouter } from 'react-router'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, routeFetch, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { CompaniesPage } from './CompaniesPage'

const fetchMock = vi.fn()
const GLOBAL = [{ level: 'GLOBAL', id: null }]
const me = (permissions: object) => () =>
  json(200, { userId: 1, username: 'ram', displayName: 'Ram', mustChangePassword: false, permissions })
const COMPANIES = () => json(200, [
  { id: 7, code: 'KTM-PHARMA', name: 'Kathmandu Pharma', panVatNo: '601234567', active: true, version: 0 },
])

function renderPage() {
  return renderWithProviders(<MemoryRouter><CompaniesPage /></MemoryRouter>)
}

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

describe('CompaniesPage', () => {
  it('lists companies and offers "New company" to global managers', async () => {
    routeFetch(fetchMock, {
      'GET /api/v1/auth/me': me({ 'organization.read': GLOBAL, 'organization.company.manage': GLOBAL }),
      'GET /api/v1/companies': COMPANIES,
    })
    renderPage()

    expect(await screen.findByText('KTM-PHARMA')).toBeTruthy()
    expect(await screen.findByRole('button', { name: /New company/ })).toBeTruthy()
  })

  it('hides "New company" without global manage permission', async () => {
    routeFetch(fetchMock, {
      'GET /api/v1/auth/me': me({ 'organization.read': GLOBAL }),
      'GET /api/v1/companies': COMPANIES,
    })
    renderPage()

    expect(await screen.findByText('KTM-PHARMA')).toBeTruthy()
    expect(screen.queryByRole('button', { name: /New company/ })).toBeNull()
  })

  it('explains limited access when the full list is not allowed', async () => {
    routeFetch(fetchMock, {
      'GET /api/v1/auth/me': me({ 'organization.read': [{ level: 'COMPANY', id: 7 }] }),
      'GET /api/v1/companies': () => json(403, { status: 403, code: 'ACCESS_DENIED' }),
    })
    renderPage()

    expect(await screen.findByText(/Your access is limited to specific companies/)).toBeTruthy()
  })

  it('shows the translated duplicate-code error when creating', async () => {
    routeFetch(fetchMock, {
      'GET /api/v1/auth/me': me({ 'organization.read': GLOBAL, 'organization.company.manage': GLOBAL }),
      'GET /api/v1/companies': COMPANIES,
      'POST /api/v1/companies': () => json(409, { status: 409, code: 'DUPLICATE_CODE' }),
    })
    renderPage()
    const user = userEvent.setup()

    await user.click(await screen.findByRole('button', { name: /New company/ }))
    const dialog = within(await screen.findByRole('dialog'))
    await user.type(dialog.getByLabelText('Code'), 'KTM-PHARMA')
    await user.type(dialog.getByLabelText('Name'), 'Another Pharma')
    await user.type(dialog.getByLabelText('PAN / VAT number'), '609999999')
    await user.click(dialog.getByRole('button', { name: 'Save' }))

    expect(await screen.findByText('This code is already used. Choose another one.')).toBeTruthy()
  })
})