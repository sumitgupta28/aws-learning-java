import { screen } from '@testing-library/react'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import { getProfile } from '../api/auth'
import { renderWithProviders } from '../testUtils'
import { DashboardPage } from './DashboardPage'

vi.mock('../api/auth', () => ({ getProfile: vi.fn() }))
vi.mock('../auth/AuthContext', () => ({ useAuth: () => ({ logout: vi.fn() }) }))
const mockedProfile = vi.mocked(getProfile)

beforeEach(() => mockedProfile.mockReset())

describe('DashboardPage', () => {
  it('renders the protected user profile', async () => {
    mockedProfile.mockResolvedValue({
      id: 'user-123',
      email: 'ada@example.com',
      regionCode: 'US',
      createdAt: '2026-01-01T00:00:00Z',
    })
    renderWithProviders(<DashboardPage />, ['/dashboard'])

    expect(await screen.findByRole('heading', { name: 'ada@example.com' })).toBeInTheDocument()
    expect(screen.getByText('user-123')).toBeInTheDocument()
    expect(screen.getByText('United States (US)')).toBeInTheDocument()
    expect(screen.getByText('Active')).toBeInTheDocument()
  })
})
