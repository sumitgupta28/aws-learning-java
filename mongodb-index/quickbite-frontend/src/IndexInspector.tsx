import { Database, Loader2 } from 'lucide-react'
import { useState } from 'react'
import { errorMessage, fetchIndexes } from './api'
import type { IndexInfo } from './types'

const KIND_STYLE: Record<string, string> = {
  unique: 'bg-purple-100 text-purple-800',
  '2dsphere': 'bg-sky-100 text-sky-800',
  multikey: 'bg-teal-100 text-teal-800',
  compound: 'bg-indigo-100 text-indigo-800',
  'compound ESR': 'bg-indigo-100 text-indigo-800',
  TTL: 'bg-rose-100 text-rose-800',
  primary: 'bg-slate-100 text-slate-700',
}

export default function IndexInspector() {
  const [indexes, setIndexes] = useState<IndexInfo[] | null>(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  const load = async () => {
    setLoading(true)
    setError(null)
    try {
      setIndexes(await fetchIndexes())
    } catch (e) {
      setError(errorMessage(e))
    } finally {
      setLoading(false)
    }
  }

  const collections = indexes ? [...new Set(indexes.map((i) => i.collection))] : []

  return (
    <section className="rounded-xl bg-white p-4 shadow-sm">
      <div className="flex items-center justify-between">
        <h2 className="flex items-center gap-2 font-semibold text-slate-900">
          <Database size={18} /> Database Index Inspector
        </h2>
        <button onClick={load} className="rounded-md bg-slate-800 px-3 py-1.5 text-sm text-white hover:bg-slate-700">
          {indexes ? 'Refresh' : 'Load indexes'}
        </button>
      </div>
      {loading && <Loader2 className="mt-3 animate-spin text-slate-500" size={18} />}
      {error && (
        <p role="alert" className="mt-3 rounded-md bg-red-50 p-3 text-sm text-red-700">
          {error}
        </p>
      )}
      {collections.map((c) => (
        <div key={c} className="mt-4">
          <h3 className="text-sm font-semibold text-slate-700">{c}</h3>
          <ul className="mt-1 divide-y divide-slate-100 rounded-md border border-slate-200">
            {indexes!
              .filter((i) => i.collection === c)
              .map((i) => (
                <li key={i.name} className="flex flex-wrap items-center gap-2 p-2 text-sm">
                  <code className="font-medium text-slate-900">{i.name}</code>
                  <code className="text-xs text-slate-500">
                    {'{ '}
                    {i.keys.map((k) => `${k.field}: ${k.direction}`).join(', ')}
                    {' }'}
                  </code>
                  {i.kinds.map((k) => (
                    <span key={k} className={`rounded-full px-2 py-0.5 text-xs ${KIND_STYLE[k] ?? 'bg-slate-100'}`}>
                      {k}
                    </span>
                  ))}
                  {i.ttlSeconds !== null && <span className="text-xs text-rose-700">expires after {i.ttlSeconds}s</span>}
                </li>
              ))}
          </ul>
        </div>
      ))}
    </section>
  )
}
