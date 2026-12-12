import axios from 'axios'
import type { ApiEnvelope, Filters, GraphqlResponse, QueryResult } from './types'

const baseUrl = import.meta.env.VITE_API_BASE_URL ?? ''

export function buildParams(filters: Filters, values: Record<string, string | number | boolean | null | undefined>) {
  const params = new URLSearchParams()
  if (filters.search) params.set('search', filters.search)
  if (filters.category) params.set('category', filters.category)
  if (filters.status) params.set('status', filters.status)
  Object.entries(values).forEach(([key, value]) => {
    if (value !== undefined && value !== null && value !== '') params.set(key, String(value))
  })
  return params
}

export async function fetchPagination<P>(strategy: string, params: URLSearchParams): Promise<QueryResult> {
  const url = `${baseUrl}/api/v1/transactions/${strategy}?${params.toString()}`
  const response = await axios.get<ApiEnvelope<P>>(url)
  return { envelope: response.data, url }
}

export async function simulateInsert() {
  const response = await axios.post(`${baseUrl}/api/v1/transactions/simulate-insert`)
  return response.data as { id: number; message: string; createdAt: string }
}

export async function executeGraphql<T>(query: string, variables: Record<string, unknown> = {}) {
  const payload = { query, variables }
  const response = await axios.post<GraphqlResponse<T>>(`${baseUrl}/graphql`, payload)
  return { response: response.data, payload }
}
