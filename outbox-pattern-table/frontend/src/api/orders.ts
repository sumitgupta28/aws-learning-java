import { api } from './client'
import type { Order, PlaceOrderRequest } from './types'

export async function placeOrder(request: PlaceOrderRequest): Promise<Order> {
  const { data } = await api.post<Order>('/orders', request)
  return data
}

export async function listOrders(): Promise<Order[]> {
  const { data } = await api.get<Order[]>('/orders')
  return data
}
