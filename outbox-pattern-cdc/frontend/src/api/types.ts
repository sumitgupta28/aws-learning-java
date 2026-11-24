export type OrderStatus = 'PENDING' | 'PAID'

export interface Order {
  orderId: string
  bookIsbn: string
  price: number
  status: OrderStatus
  createdAt: string
  updatedAt: string
}

export interface PlaceOrderRequest {
  bookIsbn: string
  price: number
}
