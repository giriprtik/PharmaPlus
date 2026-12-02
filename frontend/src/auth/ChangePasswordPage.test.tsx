import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { ChangePasswordPage } from './ChangePasswordPage'
import { ME_KEY } from './useAuth'

const fetchMock = vi.fn()

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

async function fillAndSubmit(current: string, next: string, confirm: string) {
  const user = userEvent.setup()
  await user.type(screen.getByLabelText('Current password'), current)
  await user.type(screen.getByLabelText('New password'), next)
  await user.type(screen.getByLabelText('Confirm new password'), confirm)
  await user.click(screen.getByRole('button', { name: 'Change password' }))
}

describe('ChangePasswordPage', () => {
  it('catches a mismatched confirmation without calling the server', async () => {
    renderWithProviders(<ChangePasswordPage forced />)

    await fillAndSubmit('Old-Password-1', 'New-Strong-Pass-1', 'Something-Else-1')

    expect(await screen.findByText('The two new passwords do not match.')).toBeTruthy()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('marks the current password field when it is wrong', async () => {
    fetchMock.mockResolvedValueOnce(json(422, { status: 422, code: 'CURRENT_PASSWORD_INCORRECT' }))
    renderWithProviders(<ChangePasswordPage forced />)

    await fillAndSubmit('Wrong-Password-1', 'New-Strong-Pass-1', 'New-Strong-Pass-1')

    expect(await screen.findByText('The current password is incorrect.')).toBeTruthy()
  })

  it('lists the broken policy rules with the server minimum', async () => {
    fetchMock.mockResolvedValueOnce(json(422, {
      status: 422, code: 'PASSWORD_POLICY_VIOLATION',
      violations: ['TOO_SHORT', 'CONTAINS_USERNAME'], minLength: 10, maxBytes: 72,
    }))
    renderWithProviders(<ChangePasswordPage forced />)

    await fillAndSubmit('Old-Password-1', 'ram-1', 'ram-1')

    expect(await screen.findByText('At least 10 characters.')).toBeTruthy()
    expect(screen.getByText('It must not contain your username.')).toBeTruthy()
  })

  it('stores the refreshed user and confirms the change', async () => {
    fetchMock.mockResolvedValueOnce(json(200, {
      userId: 1, username: 'ram', displayName: 'Ram', mustChangePassword: false, permissions: {},
    }))
    const { queryClient } = renderWithProviders(<ChangePasswordPage forced />)

    await fillAndSubmit('Old-Password-1', 'New-Strong-Pass-1', 'New-Strong-Pass-1')

    expect(await screen.findByText('Password changed.')).toBeTruthy()
    expect(queryClient.getQueryData(ME_KEY)).toMatchObject({ mustChangePassword: false })
  })
})