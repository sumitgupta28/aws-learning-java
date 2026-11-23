export type OrderStatus = 'PENDING' | 'PAID'
export type OutboxEventStatus = 'READY' | 'SENT' | 'DEAD'

export interface Order {
  orderId: string
  bookIsbn: string
  price: number
  status: OrderStatus
  createdAt: string
  updatedAt: string
}

export interface OutboxEvent {
  eventId: string
  status: OutboxEventStatus
  aggregateType: string
  aggregateId: string
  eventType: string
  createdAt: string
  /** Epoch seconds. */
  nextAttemptAt: number
  aggregationTypeStatus: string
  attempts: number
  payload: string
  /** Epoch seconds; set once SENT. */
  ttl: number | null
  lastError: string | null
  simulateFailure: boolean | null
}

export interface PlaceOrderRequest {
  bookIsbn: string
  price: number
  simulateFailure: boolean
}
