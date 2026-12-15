import { render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { describe, expect, it, vi } from 'vitest'
import App from './App'

vi.mock('./services/api', () => ({
  api: { get: vi.fn().mockResolvedValue({ data: [] }), post: vi.fn(), delete: vi.fn() },
  errorMessage: (error) => error.message,
}))

describe('App', () => {
  it('redirects the root route to the fintech simulator', async () => {
    render(<MemoryRouter initialEntries={['/']}><App /></MemoryRouter>)
    expect(await screen.findByRole('heading', { name: /payment security, at speed/i })).toBeInTheDocument()
  })

  it('renders the ticketing route', async () => {
    render(<MemoryRouter initialEntries={['/ticketing']}><App /></MemoryRouter>)
    expect(await screen.findByRole('heading', { name: /reserve the perfect seat/i })).toBeInTheDocument()
    expect(screen.getByText('20 seats · General admission')).toBeInTheDocument()
  })
})
