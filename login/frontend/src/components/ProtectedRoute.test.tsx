import { screen } from '@testing-library/react'
import { Route, Routes } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import { renderWithProviders } from '../testUtils'
import { ProtectedRoute } from './ProtectedRoute'

const authState = vi.hoisted(() => ({ status: 'anonymous', isAuthenticated: false }))
vi.mock('../auth/AuthContext', () => ({ useAuth: () => authState }))

function renderRoute() {
  return renderWithProviders(
    <Routes>
      <Route path="/dashboard" element={<ProtectedRoute><h1>Private dashboard</h1></ProtectedRoute>} />
      <Route path="/login" element={<h1>Sign in required</h1>} />
    </Routes>,
    ['/dashboard'],
  )
}

describe('ProtectedRoute', () => {
  it('redirects anonymous visitors to sign in', () => {
    authState.status = 'anonymous'
    authState.isAuthenticated = false
    renderRoute()

    expect(screen.getByRole('heading', { name: 'Sign in required' })).toBeInTheDocument()
  })

  it('renders protected content for an authenticated session', () => {
    authState.status = 'authenticated'
    authState.isAuthenticated = true
    renderRoute()

    expect(screen.getByRole('heading', { name: 'Private dashboard' })).toBeInTheDocument()
  })
})
