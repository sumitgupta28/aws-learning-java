import type { Filters } from '../api/types'

const fieldClass = 'rounded-lg border border-slate-700 bg-slate-950 px-3 py-2 text-sm outline-none focus:border-cyan-400'

export function GlobalFilters({ filters, setFilters, onInsert, inserting }: {
  filters: Filters
  setFilters: (filters: Filters) => void
  onInsert: () => void
  inserting: boolean
}) {
  const resetFilters = () => setFilters({ search: '', category: '', status: '', size: 20 })

  return <div className="grid gap-3 rounded-xl border border-slate-800 bg-panel p-4 md:grid-cols-[2fr_1fr_1fr_auto_auto_auto]">
    <input className={fieldClass} placeholder="Search customer email" value={filters.search}
      onChange={(event) => setFilters({ ...filters, search: event.target.value })} />
    <select className={fieldClass} value={filters.category} onChange={(event) => setFilters({ ...filters, category: event.target.value })}>
      <option value="">All categories</option>{['ELECTRONICS', 'BOOKS', 'CLOUD', 'GROCERY'].map((value) => <option key={value}>{value}</option>)}
    </select>
    <select className={fieldClass} value={filters.status} onChange={(event) => setFilters({ ...filters, status: event.target.value })}>
      <option value="">All statuses</option>{['COMPLETED', 'PENDING', 'FAILED'].map((value) => <option key={value}>{value}</option>)}
    </select>
    <select className={fieldClass} value={filters.size} onChange={(event) => setFilters({ ...filters, size: Number(event.target.value) })}>
      {[10, 20, 50, 100].map((value) => <option value={value} key={value}>{value} rows</option>)}
    </select>
    <button className="rounded-lg border border-slate-600 bg-slate-900 px-4 py-2 text-sm font-semibold text-slate-200 transition hover:border-violet-400 hover:text-white disabled:opacity-50" onClick={resetFilters}>
      Reset filters
    </button>
    <button className="rounded-lg bg-violet-600 px-4 py-2 text-sm font-semibold text-white transition hover:bg-violet-500 disabled:opacity-50" onClick={onInsert} disabled={inserting}>
      {inserting ? 'Inserting…' : '+ Simulate live insert'}
    </button>
  </div>
}
