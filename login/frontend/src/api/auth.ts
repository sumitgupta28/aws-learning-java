import { getCountryPreference } from '../countries'
import { api } from './client'
import type { AuthResponse, Credentials, UserProfile } from './types'

export async function register(credentials: Credentials): Promise<void> {
  await api.post('/api/v1/auth/register', credentials)
}

export async function login(credentials: Credentials): Promise<AuthResponse> {
  const { data } = await api.post<AuthResponse>('/api/v1/auth/login', credentials)
  return data
}

export async function logout(): Promise<void> {
  await api.post('/api/v1/auth/logout', undefined, {
    headers: { 'X-Region-Code': getCountryPreference() },
  })
}

export async function getProfile(): Promise<UserProfile> {
  const { data } = await api.get<UserProfile>('/api/v1/users/me')
  return data
}
