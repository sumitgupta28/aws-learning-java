import { screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { Route, Routes, useLocation } from 'react-router-dom'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { renderWithProviders } from '../testUtils'
import { LoginPage } from './LoginPage'

const login = vi.fn()
vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ login }) }))

function Destination() {
  const { pathname } = useLocation()
  return <output>{pathname}</output>
}

beforeEach(() => {
  login.mockReset()
  localStorage.clear()
})

describe('LoginPage', () => {
  it('submits credentials and returns the visitor to a protected route', async () => {
    login.mockResolvedValue(undefined)
    renderWithProviders(
      <Routes>
        <Route path="/login" element={<LoginPage />} />
        <Route path="/dashboard" element={<Destination />} />
      </Routes>,
      [{ pathname: '/login', state: { from: '/dashboard' } }],
    )
    const user = userEvent.setup()
    await user.type(screen.getByLabelText('Email address'), 'ada@example.com')
    await user.type(screen.getByLabelText('Password'), 'password')
    await user.selectOptions(screen.getByLabelText('Country or region'), 'CA')
    await user.click(screen.getByRole('button', { name: 'Sign in' }))

    await waitFor(() => expect(login).toHaveBeenCalledWith({
      email: 'ada@example.com',
      password: 'password',
      regionCode: 'CA',
    }))
    expect(localStorage.getItem('login.countryCode')).toBe('CA')
    expect(await screen.findByText('/dashboard')).toBeInTheDocument()
  })
})
