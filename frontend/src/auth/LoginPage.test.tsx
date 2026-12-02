import { screen } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { clearCsrfCookie, json, setCsrfCookie } from '../test/http'
import { renderWithProviders } from '../test/render'
import { LoginPage } from './LoginPage'
import { ME_KEY } from './useAuth'

const fetchMock = vi.fn()
const RAM = { userId: 1, username: 'ram', displayName: 'Ram', mustChangePassword: false, permissions: {} }

beforeEach(() => {
  fetchMock.mockReset()
  vi.stubGlobal('fetch', fetchMock)
  setCsrfCookie()
})

afterEach(() => {
  vi.unstubAllGlobals()
  clearCsrfCookie()
})

async function fillAndSubmit(username: string, password: string) {
  const user = userEvent.setup()
  if (username) await user.type(screen.getByLabelText('Username'), username)
  if (password) await user.type(screen.getByLabelText('Password'), password)
  await user.click(screen.getByRole('button', { name: 'Sign in' }))
}

describe('LoginPage', () => {
  it('asks for missing fields without calling the server', async () => {
    renderWithProviders(<LoginPage />)

    await fillAndSubmit('', '')

    expect(await screen.findByText('Please enter your username.')).toBeTruthy()
    expect(await screen.findByText('Please enter your password.')).toBeTruthy()
    expect(fetchMock).not.toHaveBeenCalled()
  })

  it('shows the translated error and clears only the password after a failed login', async () => {
    fetchMock.mockResolvedValueOnce(json(401, { status: 401, code: 'INVALID_CREDENTIALS' }))
    renderWithProviders(<LoginPage />)

    await fillAndSubmit('ram', 'Wrong-Password-1')

    expect(await screen.findByText('Incorrect username or password.')).toBeTruthy()
    expect((screen.getByLabelText('Password') as HTMLInputElement).value).toBe('')
    expect((screen.getByLabelText('Username') as HTMLInputElement).value).toBe('ram')
  })

  it('stores the user after a successful login', async () => {
    fetchMock.mockResolvedValueOnce(json(200, RAM))
    const { queryClient } = renderWithProviders(<LoginPage />)

    await fillAndSubmit('ram', 'Correct-Horse-1')

    await vi.waitFor(() => expect(queryClient.getQueryData(ME_KEY)).toMatchObject({ username: 'ram' }))
  })
})