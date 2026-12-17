import axios, { AxiosError, type AxiosRequestConfig } from 'axios'
import { setAccessToken, getAccessToken } from '../auth/tokenStore'
import { getCountryPreference } from '../countries'
import type { AuthResponse, ProblemDetail } from './types'

const baseURL = import.meta.env.VITE_API_BASE_URL ?? 'http://localhost:8099'

export const api = axios.create({ baseURL, withCredentials: true })
export const refreshClient = axios.create({ baseURL, withCredentials: true })

let refreshPromise: Promise<AuthResponse> | null = null

export function refreshSession(): Promise<AuthResponse> {
  if (!refreshPromise) {
    refreshPromise = refreshClient
      .post<AuthResponse>('/api/v1/auth/refresh', undefined, {
        headers: { 'X-Region-Code': getCountryPreference() },
      })
      .then(({ data }) => {
        setAccessToken(data.accessToken)
        return data
      })
      .finally(() => {
        refreshPromise = null
      })
  }
  return refreshPromise
}

api.interceptors.request.use((config) => {
  const token = getAccessToken()
  if (token) {
    config.headers.Authorization = `Bearer ${token}`
  }
  return config
})

interface RetriableRequest extends AxiosRequestConfig {
  _retry?: boolean
}

api.interceptors.response.use(
  (response) => response,
  async (error: AxiosError) => {
    const originalRequest = error.config as RetriableRequest | undefined
    const isRefreshExcluded = originalRequest?.url?.includes('/api/v1/auth/')

    if (error.response?.status !== 401 || !originalRequest || originalRequest._retry || isRefreshExcluded) {
      return Promise.reject(error)
    }

    originalRequest._retry = true
    try {
      const refreshed = await refreshSession()
      originalRequest.headers = { ...originalRequest.headers, Authorization: `Bearer ${refreshed.accessToken}` }
      return api.request(originalRequest)
    } catch (refreshError) {
      setAccessToken(null)
      return Promise.reject(refreshError)
    }
  },
)

export function apiErrorMessage(error: unknown, fallback: string): string {
  if (!axios.isAxiosError(error)) return error instanceof Error ? error.message : fallback
  const problem = error.response?.data as ProblemDetail | undefined
  if (problem?.detail) return problem.detail
  if (problem?.title) return problem.title
  if (!error.response) return 'Unable to reach the authentication service. Please try again.'
  return fallback
}
