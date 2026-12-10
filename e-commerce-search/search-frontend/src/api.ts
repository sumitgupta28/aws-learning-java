import axios from 'axios'
import type { Filters, SearchResponse } from './types'

const http = axios.create({
  baseURL: import.meta.env.VITE_API_URL ?? 'http://localhost:8099',
  paramsSerializer: { indexes: null },
})

export async function searchProducts(f: Filters, signal?: AbortSignal): Promise<SearchResponse> {
  const params: Record<string, unknown> = { sort: f.sort }
  if (f.q.trim()) params.q = f.q.trim()
  if (f.categoryId !== null) params.categoryId = f.categoryId
  if (f.minPrice) params.minPrice = f.minPrice
  if (f.maxPrice) params.maxPrice = f.maxPrice
  if (f.tags.length) params.tags = f.tags
  if (f.color) params.color = f.color
  const { data } = await http.get<SearchResponse>('/api/products/search', { params, signal })
  return data
}
