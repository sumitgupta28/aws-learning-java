import { useEffect, useState } from 'react'
import { buildParams, fetchPagination } from '../api/client'
import type { QueryResult } from '../api/types'
import { type ViewProps, button } from './shared'

const rows = [
  { name: 'Offset', strategy: 'offset', params: { offset: 90000, limit: 20 }, note: 'Scans skipped rows' },
  { name: 'Page', strategy: 'page', params: { page: 4501, pageSize: 20 }, note: 'Scan + COUNT(*)' },
  { name: 'Cursor', strategy: 'cursor', params: { limit: 20 }, note: 'First tuple boundary' },
  { name: 'Keyset', strategy: 'keyset', params: { sinceId: 90000, limit: 20 }, note: 'Direct id seek' },
  { name: 'Time', strategy: 'time', params: { limit: 20 }, note: 'Composite index' },
]

export function BenchmarkView({ filters, revision }: ViewProps) {
  const [results, setResults] = useState<Record<string, QueryResult>>({})
  const [running, setRunning] = useState(false)
  const [error, setError] = useState('')
  const run = async () => {
    setRunning(true); setError(''); setResults({})
    try {
      const values = await Promise.all(rows.map(async (row) => [row.strategy, await fetchPagination(
        row.strategy, buildParams({ ...filters, size: 20 }, row.params))] as const))
      setResults(Object.fromEntries(values))
    } catch (caught) { setError(caught instanceof Error ? caught.message : 'Benchmark failed') }
    finally { setRunning(false) }
  }
  useEffect(() => { void run() }, [revision])
  return <section className="space-y-4">
    <div className="flex items-end justify-between gap-4"><div><h2 className="text-2xl font-semibold">Benchmark & compare</h2>
      <p className="text-sm text-slate-400">Side-by-side requests through the same filters and PostgreSQL dataset.</p></div>
      <button className={button} onClick={() => void run()} disabled={running}>{running ? 'Running…' : 'Run comparison'}</button></div>
    {error && <div className="text-rose-300">{error}</div>}
    <div className="grid gap-3 lg:grid-cols-5">{rows.map((row) => {
      const result = results[row.strategy]
      const diagnostics = result?.envelope.diagnostics
      return <article className="rounded-xl border border-slate-800 bg-panel p-4" key={row.strategy}>
        <div className="text-lg font-semibold">{row.name}</div><div className="mt-1 text-xs text-slate-500">{row.note}</div>
        <div className="my-5 font-mono text-3xl text-cyan-300">{diagnostics ? `${diagnostics.executionTimeMs} ms` : '—'}</div>
        <div className="text-xs text-slate-400">Rows: {result?.envelope.data.length ?? '—'}</div>
        <div className="mt-2 text-xs text-slate-400">{diagnostics?.countQueryExecuted ? 'COUNT(*)' : 'No count query'}</div>
        <code className="mt-4 block h-16 overflow-hidden break-all text-[10px] text-slate-600">{result?.url}</code>
      </article>
    })}</div>
  </section>
}
