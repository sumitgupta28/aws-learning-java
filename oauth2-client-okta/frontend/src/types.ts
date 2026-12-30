export interface UserProfile {
  subject: string
  name: string
  email: string | null
}

export interface CreateOrderRequest {
  item: string
  quantity: number
}

export interface Order {
  id: string
  item: string
  quantity: number
  createdAt: string
}
