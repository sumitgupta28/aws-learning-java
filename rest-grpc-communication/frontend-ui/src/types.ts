export type Tier = 'STANDARD' | 'PREMIUM'

export interface ShippingAddress {
  line1: string
  city: string
  state: string
  postalCode: string
  country: string
}

export interface User {
  userId: string
  fullName: string
  email: string
  tier: Tier
  shippingAddress: ShippingAddress
  /** Masked payment token sent to order-service, never a real card number. */
  defaultPaymentMethod: string
}

export interface Product {
  productId: string
  sku: string
  name: string
  description: string
  category: string
  unitPrice: number
  currency: 'USD'
  stockQuantity: number
}

export interface CartItem {
  product: Product
  quantity: number
}

export type SimulationMode = 'APPROVE' | 'DECLINE' | 'SIMULATE_TIMEOUT' | 'SIMULATE_UNAVAILABLE'

export type OrderStatus = 'PENDING' | 'CONFIRMED' | 'FAILED'

export interface OrderItemRequest {
  productId: string
  quantity: number
  unitPrice: number
}

export interface PlaceOrderRequest {
  userId: string
  items: OrderItemRequest[]
  totalAmount: number
  currency: string
  paymentMethodToken: string
  simulationMode: SimulationMode
}

export interface OrderItem extends OrderItemRequest {
  lineTotal: number
}

export interface Order {
  orderId: string
  userId: string
  status: OrderStatus
  totalAmount: number
  currency: string
  paymentMethodToken: string
  simulationMode: SimulationMode
  transactionId: string | null
  failureReason: string | null
  paymentAttempts: number
  paymentLatencyMs: number | null
  items: OrderItem[]
  createdAt: string
  updatedAt: string
}

export interface FieldError {
  field: string
  message: string
}

/** RFC 7807 body returned by order-service (application/problem+json) plus its extension members. */
export interface ProblemDetail {
  type?: string
  title?: string
  status?: number
  detail?: string
  instance?: string
  orderId?: string
  grpcStatus?: string
  attempts?: number
  latencyMs?: number
  errors?: FieldError[]
}

/** Normalised error shown by the ErrorBanner. */
export interface ApiProblem {
  title: string
  detail?: string
  status?: number
  instance?: string
  orderId?: string
  grpcStatus?: string
  attempts?: number
  latencyMs?: number
  errors: FieldError[]
  /** True when no HTTP response was received (network error, proxy down, client timeout). */
  network: boolean
}
