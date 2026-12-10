import { useEffect, useState } from 'react'
import { searchProducts } from './api'
import { EMPTY_FILTERS } from './constants'
import FilterSidebar from './FilterSidebar'
import ProductCard from './ProductCard'
import type { Filters, Product, SortOption } from './types'
import { useDebounced } from './useDebounced'

export default function App() {
  const [filters, setFilters] = useState<Filters>(EMPTY_FILTERS)
  const [products, setProducts] = useState<Product[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState<string | null>(null)

  const debounced = useDebounced(filters, 300)

  useEffect(() => {
    const controller = new AbortController()
    setLoading(true)
    setError(null)
    searchProducts(debounced, controller.signal)
      .then((res) => {
        setProducts(res.items)
        setLoading(false)
      })
      .catch((err) => {
        if (controller.signal.aborted) return
        setError(err instanceof Error ? err.message : 'Search failed')
        setProducts([])
        setLoading(false)
      })
    return () => controller.abort()
  }, [debounced])

  const patch = (p: Partial<Filters>) => setFilters((f) => ({ ...f, ...p }))
  const hasText = debounced.q.trim() !== ''

  return (
    <div className="min-h-screen bg-slate-100">
      <header className="bg-white shadow-sm">
        <div className="mx-auto flex max-w-7xl flex-col gap-3 px-4 py-4 sm:flex-row sm:items-center">
          <h1 className="text-xl font-bold text-indigo-700">ShopSearch</h1>
          <input
            type="search"
            value={filters.q}
            onChange={(e) => patch({ q: e.target.value })}
            placeholder="Search products, e.g. wireless headphones"
            aria-label="Search products"
            className="flex-1 rounded-md border border-slate-300 px-3 py-2 text-sm focus:border-indigo-500 focus:outline-none"
          />
          <select
            value={filters.sort}
            onChange={(e) => patch({ sort: e.target.value as SortOption })}
            aria-label="Sort"
            className="rounded-md border border-slate-300 px-2 py-2 text-sm"
          >
            <option value="relevance">Relevance</option>
            <option value="price_asc">Price: Low to High</option>
            <option value="price_desc">Price: High to Low</option>
          </select>
        </div>
      </header>

      <main className="mx-auto grid max-w-7xl gap-6 px-4 py-6 lg:grid-cols-[16rem_1fr]">
        <FilterSidebar filters={filters} onChange={patch} onClear={() => setFilters(EMPTY_FILTERS)} />

        <section>
          <p className="mb-3 text-sm text-slate-600" aria-live="polite">
            {loading ? 'Searching…' : `${products.length} result${products.length === 1 ? '' : 's'}`}
          </p>

          {error && (
            <div role="alert" className="rounded-md bg-red-50 p-4 text-sm text-red-700">
              {error}
            </div>
          )}

          {loading ? (
            <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
              {Array.from({ length: 6 }, (_, i) => (
                <div key={i} className="h-52 animate-pulse rounded-lg bg-slate-200" />
              ))}
            </div>
          ) : (
            !error &&
            (products.length === 0 ? (
              <div className="rounded-lg bg-white p-10 text-center text-slate-500">
                <p className="font-medium">No products found</p>
                <p className="text-sm">Try different keywords or clear some filters.</p>
              </div>
            ) : (
              <div className="grid gap-4 sm:grid-cols-2 xl:grid-cols-3">
                {products.map((p) => (
                  <ProductCard key={p.id} product={p} showRelevance={hasText} />
                ))}
              </div>
            ))
          )}
        </section>
      </main>
    </div>
  )
}
