import { useCallback, useEffect, useState } from 'react'
import { api, errorMessage } from '../services/api'

const HIDDEN_PREFIX = '__'

function KeyCard({ view }) {
  const properties = Object.entries(view.properties ?? {})
  const entries = Object.entries(view.entries ?? {})
  return (
    <section className="rounded-xl border border-white/10 bg-slate-950/60 p-3" aria-label={view.key}>
      <p className="break-all font-mono text-xs font-semibold text-cyan-300">{view.key}</p>
      <p className="mt-1 text-[11px] text-slate-500">{view.structure}</p>
      <p className="mt-1 text-xs text-slate-400">{view.role}</p>
      {properties.length > 0 && (
        <dl className="mt-3 grid grid-cols-2 gap-x-3 gap-y-1 text-xs">
          {properties.map(([name, value]) => (
            <div key={name} className="contents">
              <dt className="text-slate-500">{name}</dt>
              <dd className="text-right font-mono text-slate-200">{value}</dd>
            </div>
          ))}
        </dl>
      )}
      {view.structure === 'Hash' && (
        <div className="mt-3">
          <p className="text-[11px] font-semibold uppercase tracking-wider text-slate-500">
            {entries.length} field{entries.length === 1 ? '' : 's'}
          </p>
          <ul className="mt-1 max-h-60 space-y-1 overflow-y-auto pr-1">
            {entries.map(([field, value]) => (
              <li
                key={field}
                className={`rounded-lg px-2 py-1 font-mono text-[11px] ${
                  field.startsWith(HIDDEN_PREFIX) ? 'bg-white/[0.02] text-slate-500' : 'bg-white/5 text-slate-200'
                }`}
              >
                <span className="break-all">{field}</span>
                <span className="block break-all text-slate-500">{value}</span>
              </li>
            ))}
          </ul>
        </div>
      )}
    </section>
  )
}

/** Live, read-only view of the Redis keys that manage a filter. */
export default function RedisStatePanel({ path, refreshKey = 0, pollMs = 0 }) {
  const [views, setViews] = useState([])
  const [error, setError] = useState('')

  const load = useCallback(async () => {
    try {
      const { data } = await api.get(path)
      setViews(Array.isArray(data) ? data : [])
      setError('')
    } catch (exception) {
      setError(errorMessage(exception))
    }
  }, [path])

  useEffect(() => {
    load()
    if (!pollMs) return undefined
    const timer = setInterval(load, pollMs)
    return () => clearInterval(timer)
  }, [load, refreshKey, pollMs])

  return (
    <aside className="panel p-5" aria-label="Redis data">
      <div className="flex items-center justify-between">
        <div>
          <p className="eyebrow">Redis data</p>
          <h2 className="mt-1 text-lg font-bold text-white">Filter storage</h2>
        </div>
        <button type="button" className="button-secondary" onClick={load}>Refresh</button>
      </div>
      {error && <p role="alert" className="mt-3 text-sm text-rose-300">{error}</p>}
      <div className="mt-4 space-y-3">
        {views.map((view) => <KeyCard key={view.key} view={view} />)}
      </div>
    </aside>
  )
}
