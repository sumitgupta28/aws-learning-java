import { render, screen, waitFor } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import FintechPage from './FintechPage'
import { api } from '../services/api'

vi.mock('../services/api', () => ({
  api: { get: vi.fn(), post: vi.fn() },
  errorMessage: () => 'Request failed',
}))

describe('FintechPage', () => {
  beforeEach(() => {
    vi.clearAllMocks()
    api.get.mockImplementation(async (path) => ({
      data: path === '/fintech/redis'
        ? [{ key: 'filter-demo:fintech:blocked', structure: 'Hash', role: 'Authoritative', properties: {}, entries: { 'merchant:flagged': 'seed' } }]
        : { approximateElementCount: 4, seededItems: ['merchant-flagged-001'], addedItems: [] },
    }))
  })

  it('loads the sanctions list and authorizes a payment', async () => {
    api.post.mockResolvedValue({ data: { authorized: true, reason: 'Cleared to process.' } })
    const user = userEvent.setup()
    render(<FintechPage />)

    expect(await screen.findByText('merchant-flagged-001')).toBeInTheDocument()
    expect(await screen.findByText('filter-demo:fintech:blocked')).toBeInTheDocument()
    await user.type(screen.getByLabelText('Merchant ID'), 'merchant-open-market')
    await user.type(screen.getByLabelText('Card hash'), 'hash-4242424242424242')
    await user.type(screen.getByLabelText('Amount (USD)'), '89.50')
    await user.click(screen.getByRole('button', { name: /authorize payment/i }))

    expect(await screen.findByRole('status')).toHaveTextContent('Payment authorized')
    await waitFor(() => expect(api.post).toHaveBeenCalledWith('/fintech/screen', {
      merchantId: 'merchant-open-market',
      cardHash: 'hash-4242424242424242',
    }))
  })
})
