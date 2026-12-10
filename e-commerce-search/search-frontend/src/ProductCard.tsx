import { CATEGORIES } from './constants'
import type { Product } from './types'

export default function ProductCard({ product, showRelevance }: { product: Product; showRelevance: boolean }) {
  const category = CATEGORIES.find((c) => c.id === product.categoryId)?.name ?? `Category ${product.categoryId}`
  return (
    <article className="flex flex-col rounded-lg bg-white p-4 shadow-sm ring-1 ring-slate-200">
      <div className="flex items-start justify-between gap-2">
        <h3 className="font-semibold text-slate-900">{product.name}</h3>
        {showRelevance && product.relevance !== null && (
          <span
            title="Relevance score"
            className="shrink-0 rounded bg-amber-100 px-1.5 py-0.5 text-[10px] font-medium text-amber-800"
          >
            {product.relevance.toFixed(3)}
          </span>
        )}
      </div>
      <p className="text-xs text-slate-500">
        {category} · ID {product.categoryId}
      </p>
      <p className="mt-2 text-lg font-bold text-indigo-600">${product.price.toFixed(2)}</p>
      <p className="mt-1 line-clamp-2 text-sm text-slate-600">{product.description}</p>
      <div className="mt-3 flex flex-wrap gap-1">
        {product.tags.map((t) => (
          <span key={t} className="rounded-full bg-indigo-50 px-2 py-0.5 text-xs text-indigo-700">
            {t}
          </span>
        ))}
      </div>
      <dl className="mt-3 grid grid-cols-2 gap-x-2 gap-y-1 text-xs">
        {Object.entries(product.attributes).map(([k, v]) => (
          <div key={k} className="contents">
            <dt className="text-slate-500">{k.replace(/_/g, ' ')}</dt>
            <dd className="font-medium text-slate-800">{String(v)}</dd>
          </div>
        ))}
      </dl>
    </article>
  )
}
