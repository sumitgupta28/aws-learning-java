import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { register } from '../api/auth'
import { renderWithProviders } from '../testUtils'
import { RegisterPage } from './RegisterPage'

vi.mock('../api/auth', () => ({ register: vi.fn() }))
const mockedRegister = vi.mocked(register)

function CurrentPath() {
  const { pathname, state } = useLocation()
  return <output data-testid="location">{pathname}:{state?.message}</output>
}

function renderPage() {
  return renderWithProviders(
    <Routes>
      <Route path="/register" element={<RegisterPage />} />
      <Route path="/login" element={<CurrentPath />} />
    </Routes>,
    ['/register'],
  )
}

async function enterRegistration(email = 'ada@example.com') {
  const user = userEvent.setup()
  await user.type(screen.getByLabelText('Email address'), email)
  await user.type(screen.getByLabelText('Password'), 'SecurePass123')
  await user.type(screen.getByLabelText('Confirm password'), 'SecurePass123')
  return user
}

describe('RegisterPage', () => {
  beforeEach(() => {
    mockedRegister.mockReset()
    localStorage.clear()
  })

  it('does not submit invalid account details', async () => {
    renderPage()
    const user = userEvent.setup()
    await user.type(screen.getByLabelText('Email address'), 'invalid')
    await user.type(screen.getByLabelText('Password'), 'short')
    await user.type(screen.getByLabelText('Confirm password'), 'different')
    await user.click(screen.getByRole('button', { name: 'Create account' }))

    expect(await screen.findByText('Enter a valid email address.')).toBeInTheDocument()
    expect(screen.getByText('Use at least 12 characters.')).toBeInTheDocument()
    expect(screen.getByText('Passwords do not match.')).toBeInTheDocument()
    expect(mockedRegister).not.toHaveBeenCalled()
  })

  it('sends the API payload and redirects to login after registration', async () => {
    mockedRegister.mockResolvedValue(undefined)
    renderPage()
    const user = await enterRegistration()
    await user.selectOptions(screen.getByLabelText('Country or region'), 'IN')
    await user.click(screen.getByRole('button', { name: 'Create account' }))

    await waitFor(() => expect(mockedRegister).toHaveBeenCalledWith({
      email: 'ada@example.com',
      password: 'SecurePass123',
      regionCode: 'IN',
    }))
    expect(localStorage.getItem('login.countryCode')).toBe('IN')
    expect(await screen.findByTestId('location')).toHaveTextContent('/login:Account created. Sign in to continue.')
  })
})
