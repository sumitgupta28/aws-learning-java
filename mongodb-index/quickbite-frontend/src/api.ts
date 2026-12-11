import axios from 'axios'
import type { IndexInfo, Order, Restaurant, SendCodeResponse, User, VerifyCodeResponse } from './types'

const http = axios.create({ baseURL: import.meta.env.VITE_API_URL ?? 'http://localhost:8100' })

export function errorMessage(err: unknown): string {
  if (axios.isAxiosError(err)) return err.response?.data?.detail ?? err.message
  return err instanceof Error ? err.message : 'Unexpected error'
}

export const nearby = (lng: number, lat: number, maxDistanceMeters: number, tag: string | null) =>
  http
    .get<Restaurant[]>('/api/restaurants/nearby', {
      params: { lng, lat, maxDistanceMeters, ...(tag ? { tag } : {}) },
    })
    .then((r) => r.data)

export const listOrders = (userId: string, status: string) =>
  http.get<Order[]>('/api/orders', { params: { userId, status } }).then((r) => r.data)

export const placeOrder = (userId: string, restaurantName: string, items: string[], total: number) =>
  http.post<Order>('/api/orders', { userId, restaurantName, items, total }).then((r) => r.data)

export const login = (email: string) => http.post<User>('/api/users/login', { email }).then((r) => r.data)

export const register = (email: string, name: string) =>
  http.post<User>('/api/users/register', { email, name }).then((r) => r.data)

export const sendCode = (email: string) =>
  http.post<SendCodeResponse>('/api/auth/send-code', { email }).then((r) => r.data)

export const verifyCode = (email: string, code: string) =>
  http.post<VerifyCodeResponse>('/api/auth/verify-code', { email, code }).then((r) => r.data)

export const fetchIndexes = () => http.get<IndexInfo[]>('/api/debug/indexes').then((r) => r.data)
