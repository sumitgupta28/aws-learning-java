import { useState } from 'react'
import { buildParams } from '../api/client'
import type { OffsetPage } from '../api/types'
import { usePaginationQuery } from '../api/usePaginationQuery'
import { ViewShell } from '../components/ViewShell'
import { button, type ViewProps } from './shared'

export function OffsetView({ filters, revision }: ViewProps) {
  const [offset, setOffset] = useState(0)
  const params = buildParams(filters, { offset, limit: filters.size }).toString()
  const query = usePaginationQuery<OffsetPage>('offset', `${params}&revision=${revision}`)
  const controls = <div className="flex flex-wrap items-center gap-2">
    <label className="text-sm text-slate-400">Offset <input type="number" min="0" className="ml-2 w-28 rounded border border-slate-700 bg-slate-950 p-2" value={offset} onChange={(e) => setOffset(Number(e.target.value))} /></label>
    {[0, 1000, 50000, 90000].map((value) => <button className={button} key={value} onClick={() => setOffset(value)}>{value.toLocaleString()}</button>)}
    <button className={button} disabled={!offset} onClick={() => setOffset(Math.max(0, offset - filters.size))}>Previous</button>
    <button className={button} disabled={!query.envelope?.pagination.hasNext} onClick={() => setOffset(offset + filters.size)}>Next</button>
    <span className="ml-auto text-sm text-slate-400">{query.envelope?.pagination.totalElements.toLocaleString()} total rows</span>
  </div>
  return <ViewShell title="Offset pagination" description="Direct LIMIT/OFFSET. Jump to a deep offset and inspect the scan cost." controls={controls}
    envelope={query.envelope} url={query.result?.url} loading={query.loading} error={query.error} />
}
