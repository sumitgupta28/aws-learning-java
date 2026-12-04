import { render, screen, waitFor, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { AxiosError, AxiosHeaders, type AxiosResponse } from 'axios'
import { beforeEach, describe, expect, it, vi } from 'vitest'
import App from './App'
import { getOrder, listOrders, placeOrder } from './api/orderClient'
import type { Order } from './types'

vi.mock('./api/orderClient', async () => {
  const problem = await vi.importActual<typeof import('./api/problem')>('./api/problem')
  return { parseProblem: problem.parseProblem, placeOrder: vi.fn(), listOrders: vi.fn(), getOrder: vi.fn() }
})

const mockedPlace = vi.mocked(placeOrder)
const mockedList = vi.mocked(listOrders)
const mockedGet = vi.mocked(getOrder)

function order(overrides: Partial<Order> = {}): Order {
  return {
    orderId: 'o-1',
    userId: 'u-1001',
    status: 'CONFIRMED',
    totalAmount: 89.99,
    currency: 'USD',
    paymentMethodToken: 'tok_visa_4242',
    simulationMode: 'APPROVE',
    transactionId: 'txn_abc',
    failureReason: null,
    paymentAttempts: 1,
    paymentLatencyMs: 42,
    items: [{ productId: 'p-1', quantity: 1, unitPrice: 89.99, lineTotal: 89.99 }],
    createdAt: '2026-12-01T10:00:00Z',
    updatedAt: '2026-12-01T10:00:00Z',
    ...overrides,
  }
}

function httpError(status: number, data: unknown): AxiosError {
  const config = { headers: new AxiosHeaders() }
  const response = { status, statusText: '', headers: {}, config, data } as AxiosResponse
  return new AxiosError(`Request failed with status code ${status}`, 'ERR_BAD_RESPONSE', config, {}, response)
}

async function addProduct(user: ReturnType<typeof userEvent.setup>, name: string, quantity = 1) {
  if (quantity !== 1) {
    const input = screen.getByLabelText(`Quantity of ${name}`)
    await user.clear(input)
    await user.type(input, String(quantity))
  }
  await user.click(screen.getByRole('button', { name: `Add ${name} to cart` }))
}

const cart = () => screen.getByRole('region', { name: 'Cart' })

describe('App', () => {
  beforeEach(() => {
    mockedPlace.mockReset()
    mockedList.mockReset().mockResolvedValue([])
    mockedGet.mockReset()
  })

  it('switching user loads that user’s history and clears the cart', async () => {
    mockedList.mockImplementation(async (userId) =>
      userId === 'u-1002' ? [order({ orderId: 'o-grace', userId, paymentAttempts: 3 })] : [],
    )
    const user = userEvent.setup()
    render(<App />)
    await waitFor(() => expect(mockedList).toHaveBeenCalledWith('u-1001'))

    await addProduct(user, 'Wireless Mouse')
    expect(within(cart()).getByText('Wireless Mouse')).toBeInTheDocument()

    await user.selectOptions(screen.getByLabelText('Active user'), 'u-1002')

    await waitFor(() => expect(mockedList).toHaveBeenLastCalledWith('u-1002'))
    expect(await screen.findByText('o-grace')).toBeInTheDocument()
    expect(screen.getByText('retried')).toBeInTheDocument()
    expect(within(cart()).getByText('Your cart is empty.')).toBeInTheDocument()
    expect(screen.getByText('tok_mastercard_5555')).toBeInTheDocument()
  })

  it('adds, updates and removes cart items with exact totals', async () => {
    const user = userEvent.setup()
    render(<App />)

    await addProduct(user, 'USB-C Cable (2 m)', 2)
    await addProduct(user, 'USB-C Cable (2 m)') // merges into 3
    await addProduct(user, 'Wireless Mouse')
    expect(screen.getByLabelText('Cart quantity of USB-C Cable (2 m)')).toHaveValue(3)
    expect(screen.getByTestId('line-total-p-4')).toHaveTextContent('$42.30')
    expect(screen.getByTestId('cart-total')).toHaveTextContent('$72.25')

    const mouseQty = screen.getByLabelText('Cart quantity of Wireless Mouse')
    await user.clear(mouseQty)
    await user.type(mouseQty, '4')
    expect(screen.getByTestId('line-total-p-2')).toHaveTextContent('$119.80')
    expect(screen.getByTestId('cart-total')).toHaveTextContent('$162.10')

    await user.click(screen.getByRole('button', { name: 'Remove USB-C Cable (2 m)' }))
    expect(within(cart()).queryByText('USB-C Cable (2 m)')).not.toBeInTheDocument()
    expect(screen.getByTestId('cart-total')).toHaveTextContent('$119.80')

    await user.click(screen.getByRole('button', { name: 'Remove Wireless Mouse' }))
    expect(within(cart()).getByText('Your cart is empty.')).toBeInTheDocument()
    expect(screen.getByRole('button', { name: /place order/i })).toBeDisabled()
  })

  it('caps cart quantity at stock', async () => {
    const user = userEvent.setup()
    render(<App />)
    await addProduct(user, 'LED Desk Lamp', 3)
    expect(screen.getByLabelText('Cart quantity of LED Desk Lamp')).toHaveValue(3)
    expect(screen.getByRole('button', { name: 'Add LED Desk Lamp to cart' })).toBeDisabled()
  })

  it('sends the selected payment outcome with the order payload', async () => {
    mockedPlace.mockResolvedValue(order({ status: 'FAILED' }))
    const user = userEvent.setup()
    render(<App />)

    await addProduct(user, 'Mechanical Keyboard', 2)
    await addProduct(user, 'Java Coffee Mug')
    await user.click(screen.getByRole('radio', { name: /decline/i }))
    expect(screen.getByRole('radio', { name: /decline/i })).toBeChecked()
    await user.click(screen.getByRole('button', { name: /place order/i }))

    expect(mockedPlace).toHaveBeenCalledWith({
      userId: 'u-1001',
      items: [
        { productId: 'p-1', quantity: 2, unitPrice: 89.99 },
        { productId: 'p-5', quantity: 1, unitPrice: 12.5 },
      ],
      totalAmount: 192.48,
      currency: 'USD',
      paymentMethodToken: 'tok_visa_4242',
      simulationMode: 'DECLINE',
    })
  })

  it('renders a ProblemDetail error, keeps the cart and refreshes history', async () => {
    mockedPlace.mockRejectedValue(
      httpError(503, {
        type: 'about:blank',
        title: 'Payment service unavailable',
        status: 503,
        detail: 'payment-service unavailable after 3 attempts',
        orderId: 'o-failed',
        grpcStatus: 'UNAVAILABLE',
        attempts: 3,
        latencyMs: 1830,
      }),
    )
    const user = userEvent.setup()
    render(<App />)
    await waitFor(() => expect(mockedList).toHaveBeenCalledTimes(1))
    mockedList.mockResolvedValue([
      order({ orderId: 'o-failed', status: 'FAILED', transactionId: null, failureReason: 'UNAVAILABLE', paymentAttempts: 3 }),
    ])

    await addProduct(user, 'Wireless Mouse')
    await user.click(screen.getByRole('radio', { name: /simulate unavailable/i }))
    await user.click(screen.getByRole('button', { name: /place order/i }))

    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('Payment service unavailable')
    expect(alert).toHaveTextContent('payment-service unavailable after 3 attempts')
    expect(within(alert).getByText('503')).toBeInTheDocument()
    expect(within(alert).getByText('UNAVAILABLE')).toBeInTheDocument()
    expect(within(alert).getByText('3')).toBeInTheDocument()
    expect(within(alert).getByText('1830 ms')).toBeInTheDocument()
    expect(within(alert).getByText('o-failed')).toBeInTheDocument()

    await waitFor(() => expect(mockedList).toHaveBeenCalledTimes(2))
    expect(await screen.findByText('Failure: UNAVAILABLE')).toBeInTheDocument()
    expect(within(cart()).getByText('Wireless Mouse')).toBeInTheDocument()
  })

  it('renders validation errors from a 400 ProblemDetail', async () => {
    mockedPlace.mockRejectedValue(
      httpError(400, { title: 'Bad Request', status: 400, detail: 'Validation failed', errors: [{ field: 'items[0].quantity', message: 'must be positive' }] }),
    )
    const user = userEvent.setup()
    render(<App />)
    await addProduct(user, 'Wireless Mouse')
    await user.click(screen.getByRole('button', { name: /place order/i }))
    const alert = await screen.findByRole('alert')
    expect(alert).toHaveTextContent('items[0].quantity: must be positive')
  })

  it('refreshes a single order by id', async () => {
    mockedList.mockResolvedValue([order({ orderId: 'o-9', status: 'PENDING', transactionId: null })])
    mockedGet.mockResolvedValue(order({ orderId: 'o-9', status: 'CONFIRMED', transactionId: 'txn_late' }))
    const user = userEvent.setup()
    render(<App />)

    await user.click(await screen.findByRole('button', { name: 'Refresh order o-9' }))

    expect(mockedGet).toHaveBeenCalledWith('o-9')
    expect(await screen.findByText('txn_late')).toBeInTheDocument()
    expect(screen.getByText('CONFIRMED')).toBeInTheDocument()
  })
})
