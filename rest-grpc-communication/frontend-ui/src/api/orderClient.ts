import axios from 'axios'
import type { Order, PlaceOrderRequest } from '../types'

export { parseProblem } from './problem'

/** Same origin: Vite proxies /api in dev, nginx proxies /api/ to order-service in the container. */
export const api = axios.create({
  baseURL: '/api/v1',
  // Above the server's worst case (3 gRPC attempts with backoff, or a 2 s deadline) so the server's ProblemDetail wins.
  timeout: 20_000,
  headers: { Accept: 'application/json, application/problem+json' },
})

export async function placeOrder(request: PlaceOrderRequest): Promise<Order> {
  const { data } = await api.post<Order>('/orders', request)
  return data
}

export async function listOrders(userId: string): Promise<Order[]> {
  const { data } = await api.get<Order[]>('/orders', { params: { userId } })
  return data
}

export async function getOrder(orderId: string): Promise<Order> {
  const { data } = await api.get<Order>(`/orders/${encodeURIComponent(orderId)}`)
  return data
}
