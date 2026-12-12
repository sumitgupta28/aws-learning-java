import { useState } from 'react'
import { buildParams } from '../api/client'
import type { KeysetPage } from '../api/types'
import { usePaginationQuery } from '../api/usePaginationQuery'
import { ViewShell } from '../components/ViewShell'
import { button, type ViewProps } from './shared'

export function KeysetView({ filters, revision }: ViewProps) {
  const [sinceId, setSinceId] = useState(0)
  const [seek, setSeek] = useState(0)
  const page = usePaginationQuery<KeysetPage>('keyset', `${buildParams(filters, { sinceId, limit: filters.size })}&revision=${revision}`)
  const meta = page.envelope?.pagination
  const controls = <div className="flex flex-wrap items-center gap-2">
    <label className="text-sm text-slate-400">Since ID <input className="ml-2 w-32 rounded border border-slate-700 bg-slate-950 p-2" type="number" min="0" value={seek} onChange={(event) => setSeek(Number(event.target.value))} /></label>
    <button className={button} onClick={() => setSinceId(seek)}>Load after ID #{seek}</button>
    <button className={button} disabled={!meta?.hasMore} onClick={() => setSinceId(meta?.lastSeenId ?? sinceId)}>Load next seek</button>
    <span className="ml-auto rounded bg-emerald-500/10 px-3 py-2 font-mono text-sm text-emerald-300">Showing IDs {meta?.firstSeenId ?? '—'} – {meta?.lastSeenId ?? '—'}</span>
  </div>
  return <ViewShell title="Keyset (seek) pagination" description="Deterministic id index seeks avoid OFFSET and COUNT(*), while remaining easy to inspect." controls={controls}
    envelope={page.envelope} url={page.result?.url} loading={page.loading} error={page.error} />
}
