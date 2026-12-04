import { fireEvent, screen, within } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, routeFetch, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { SettingsPage } from './SettingsPage'

const fetchMock = vi.fn()
const GLOBAL = [{ level: 'GLOBAL', id: null }]
const me = () => json(200, {
  userId: 1, username: 'admin', displayName: 'Admin', mustChangePassword: false,
  permissions: { 'platform.settings.manage': GLOBAL },
})
const SETTINGS = () => json(200, [
  { key: 'security.lockout.max-attempts', type: 'INTEGER', value: '6', defaultValue: '5', min: '3', max: '10',
    clientVisible: false, changed: true, version: 2, updatedBy: 'ramesh.admin', updatedAt: '2026-12-04T03:00:00Z' },
  { key: 'sales.discount.max-without-override-percent', type: 'DECIMAL', value: '5', defaultValue: '5', min: '0', max: '100',
    clientVisible: true, changed: false, version: null },
])

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

describe('SettingsPage', () => {
  it('shows each setting with its label, unit, range and who changed it', async () => {
    routeFetch(fetchMock, { 'GET /api/v1/auth/me': me, 'GET /api/v1/settings': SETTINGS })
    renderWithProviders(<SettingsPage />)

    expect(await screen.findByText('Wrong passwords before lock')).toBeTruthy()
    expect(screen.getByText('6 attempts')).toBeTruthy()
    expect(screen.getByText('3 – 10')).toBeTruthy()
    expect(screen.getByText(/ramesh\.admin/)).toBeTruthy()
    expect(screen.getByText('Discount without supervisor')).toBeTruthy()
    expect(screen.getAllByRole('button', { name: 'Reset to default' })).toHaveLength(1)   // only the changed one
  })

  it('edits a value and sends the version it saw', async () => {
    routeFetch(fetchMock, {
      'GET /api/v1/auth/me': me,
      'GET /api/v1/settings': SETTINGS,
      'PUT /api/v1/settings/security.lockout.max-attempts': () => json(200, {}),
    })
    renderWithProviders(<SettingsPage />)

    fireEvent.click((await screen.findAllByRole('button', { name: 'Edit' }))[0])
    const dialog = await screen.findByRole('dialog')
    const input = within(dialog).getByRole('spinbutton')
    fireEvent.change(input, { target: { value: '7' } })
    fireEvent.click(within(dialog).getByRole('button', { name: 'Save' }))

    await vi.waitFor(async () => {
        const put = fetchMock.mock.calls
          .map(([input]) => input)
          .find((input): input is Request => input instanceof Request && input.method === 'PUT')
        expect(put).toBeTruthy()
        expect(put!.url).toContain('/api/v1/settings/security.lockout.max-attempts')
        expect(await put!.clone().json()).toEqual({ value: '7', version: 2 })
      })
  })
})