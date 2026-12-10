export interface Product {
  id: number
  categoryId: number
  name: string
  description: string
  price: number
  tags: string[]
  attributes: Record<string, string | number | boolean>
  relevance: number | null
}

export interface SearchResponse {
  total: number
  items: Product[]
}

export type SortOption = 'relevance' | 'price_asc' | 'price_desc'

export interface Filters {
  q: string
  sort: SortOption
  categoryId: number | null
  minPrice: string
  maxPrice: string
  tags: string[]
  color: string
}
