import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import TicketingPage from './TicketingPage'
import { api } from '../services/api'

vi.mock('../services/api', () => ({
  api: { get: vi.fn(), post: vi.fn(), delete: vi.fn() },
  errorMessage: () => 'Request failed',
}))

const seats = [...'AAAAAAAAAA', ...'BBBBBBBBBB'].map((row, index) => ({
  seatId: `${row}${index % 10 + 1}`,
  status: index === 0 ? 'HELD' : 'AVAILABLE',
  countdownSeconds: index === 0 ? 24 : 0,
}))

describe('TicketingPage', () => {
  it('uses string seat IDs and ticket endpoints', async () => {
    api.get.mockImplementation(async (path) => ({
      data: path === '/tickets/redis' ? [{ key: 'filter-demo:ticketing:seats', structure: 'Hash', role: 'Authoritative', properties: {}, entries: { A1: 'HELD|t|t' } }] : seats,
    }))
    api.post.mockResolvedValue({ data: { seatId: 'A2', status: 'HELD', countdownSeconds: 30 } })
    const user = userEvent.setup()
    render(<TicketingPage />)

    expect((await screen.findAllByText('24s')).length).toBeGreaterThan(0)
    await user.click(screen.getByRole('button', { name: 'Seat A2, available' }))

    await waitFor(() => expect(api.post).toHaveBeenCalledWith('/tickets/hold/A2'))
    expect(api.get).toHaveBeenCalledWith('/tickets/seats')
    expect(await screen.findByText('filter-demo:ticketing:seats')).toBeInTheDocument()
    expect(api.get).toHaveBeenCalledWith('/tickets/redis')
  })
})
