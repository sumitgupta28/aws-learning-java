import { CATEGORIES, COLORS, TAGS } from './constants'
import type { Filters } from './types'

interface Props {
  filters: Filters
  onChange: (patch: Partial<Filters>) => void
  onClear: () => void
}

const inputCls = 'w-full rounded-md border border-slate-300 px-2 py-1.5 text-sm focus:border-indigo-500 focus:outline-none'

export default function FilterSidebar({ filters, onChange, onClear }: Props) {
  const toggleTag = (tag: string) =>
    onChange({
      tags: filters.tags.includes(tag) ? filters.tags.filter((t) => t !== tag) : [...filters.tags, tag],
    })

  return (
    <aside className="space-y-6 rounded-lg bg-white p-4 shadow-sm lg:sticky lg:top-4 lg:self-start">
      <section>
        <h2 className="mb-2 text-sm font-semibold text-slate-700">Category</h2>
        <div className="space-y-1">
          {[{ id: null, name: 'All categories' }, ...CATEGORIES].map((c) => (
            <label key={c.name} className="flex items-center gap-2 text-sm">
              <input
                type="radio"
                name="category"
                checked={filters.categoryId === c.id}
                onChange={() => onChange({ categoryId: c.id })}
              />
              {c.name}
            </label>
          ))}
        </div>
      </section>

      <section>
        <h2 className="mb-2 text-sm font-semibold text-slate-700">Price</h2>
        <div className="flex items-center gap-2">
          <input
            type="number"
            min="0"
            placeholder="Min"
            aria-label="Minimum price"
            className={inputCls}
            value={filters.minPrice}
            onChange={(e) => onChange({ minPrice: e.target.value })}
          />
          <span className="text-slate-400">–</span>
          <input
            type="number"
            min="0"
            placeholder="Max"
            aria-label="Maximum price"
            className={inputCls}
            value={filters.maxPrice}
            onChange={(e) => onChange({ maxPrice: e.target.value })}
          />
        </div>
      </section>

      <section>
        <h2 className="mb-2 text-sm font-semibold text-slate-700">Tags</h2>
        <div className="space-y-1">
          {TAGS.map((tag) => (
            <label key={tag} className="flex items-center gap-2 text-sm">
              <input type="checkbox" checked={filters.tags.includes(tag)} onChange={() => toggleTag(tag)} />
              {tag}
            </label>
          ))}
        </div>
      </section>

      <section>
        <h2 className="mb-2 text-sm font-semibold text-slate-700">Color</h2>
        <div className="flex flex-wrap gap-2">
          {COLORS.map((color) => {
            const active = filters.color === color
            return (
              <button
                key={color}
                type="button"
                aria-pressed={active}
                onClick={() => onChange({ color: active ? '' : color })}
                className={`rounded-full border px-3 py-1 text-xs capitalize ${
                  active
                    ? 'border-indigo-600 bg-indigo-600 text-white'
                    : 'border-slate-300 text-slate-700 hover:border-indigo-400'
                }`}
              >
                {color}
              </button>
            )
          })}
        </div>
      </section>

      <button
        type="button"
        onClick={onClear}
        className="w-full rounded-md border border-slate-300 py-2 text-sm font-medium text-slate-700 hover:bg-slate-100"
      >
        Clear All Filters
      </button>
    </aside>
  )
}
