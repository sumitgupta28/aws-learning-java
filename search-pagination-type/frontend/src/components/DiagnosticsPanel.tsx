import { useState } from 'react'
import type { Diagnostics } from '../api/types'

export function DiagnosticsPanel({ diagnostics, url, raw }: { diagnostics?: Diagnostics; url?: string; raw?: unknown }) {
  const [open, setOpen] = useState(false)
  if (!diagnostics) return <div className="rounded-xl border border-dashed border-slate-700 p-5 text-slate-500">Request diagnostics appear here.</div>
  return <section className="rounded-xl border border-slate-800 bg-panel p-4 shadow-glow">
    <div className="mb-4 flex flex-wrap items-center gap-3">
      <span className="rounded bg-cyan-400/10 px-2 py-1 font-mono text-xs text-cyan-300">{diagnostics.queryStrategy}</span>
      <strong>{diagnostics.executionTimeMs} ms</strong>
      <span className="text-sm text-slate-400">{diagnostics.countQueryExecuted ? 'COUNT(*) executed' : 'No COUNT(*)'}</span>
    </div>
    <code className="block break-all rounded bg-slate-950 p-3 text-xs text-slate-300">GET {url}</code>
    <p className="mt-3 text-xs text-slate-400">{diagnostics.generatedSqlHint}</p>
    <details className="mt-3 text-xs" open={open} onToggle={(event) => setOpen(event.currentTarget.open)}>
      <summary className="cursor-pointer text-cyan-300">PostgreSQL EXPLAIN ANALYZE + raw response</summary>
      <pre className="mt-2 max-h-72 overflow-auto rounded bg-slate-950 p-3 text-slate-300">{diagnostics.explainAnalyze.join('\n')}\n\n{JSON.stringify(raw, null, 2)}</pre>
    </details>
  </section>
}
