export interface User {
  id: string
  email: string
  name: string
  createdAt: string
}

export interface Restaurant {
  id: string
  name: string
  cuisine: string
  tags: string[]
  rating: number
  longitude: number
  latitude: number
  distanceMeters: number | null
}

export interface Order {
  id: string
  userId: string
  restaurantName: string
  items: string[]
  status: 'preparing' | 'delivered'
  total: number
  orderedAt: string
}

export interface SendCodeResponse {
  email: string
  code: string
  createdAt: string
  expiresAt: string
  ttlSeconds: number
}

export interface VerifyCodeResponse {
  verified: boolean
  message: string
  user: User | null
}

export interface IndexInfo {
  collection: string
  name: string
  keys: { field: string; direction: string }[]
  kinds: string[]
  unique: boolean
  ttlSeconds: number | null
}

export type View = 'discover' | 'orders' | 'auth'
