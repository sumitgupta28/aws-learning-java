import type { Filters } from './types'

export const CATEGORIES = [
  { id: 1, name: 'Audio' },
  { id: 2, name: 'Wearables' },
  { id: 3, name: 'Home & Kitchen' },
  { id: 4, name: 'Outdoors' },
  { id: 5, name: 'Computing' },
]

export const TAGS = ['wireless', 'waterproof', 'bluetooth', 'noise-canceling', 'lightweight', 'smart', 'wired']

export const COLORS = ['black', 'white', 'silver', 'blue', 'green']

export const EMPTY_FILTERS: Filters = {
  q: '',
  sort: 'relevance',
  categoryId: null,
  minPrice: '',
  maxPrice: '',
  tags: [],
  color: '',
}
