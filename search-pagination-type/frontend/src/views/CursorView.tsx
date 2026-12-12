import { useMemo, useState } from 'react'
import { buildParams } from '../api/client'
import type { CursorPage } from '../api/types'
import { usePaginationQuery } from '../api/usePaginationQuery'
import { ViewShell } from '../components/ViewShell'
import { button, type ViewProps } from './shared'

function decodeCursor(token: string | null | undefined) {
  if (!token) return null
  try {
    const payload = token.split('.')[0].replace(/-/g, '+').replace(/_/g, '/')
    return JSON.parse(atob(payload)) as Record<string, unknown>
  } catch { return { error: 'Could not decode cursor payload' } }
}

export function CursorView({ filters, revision }: ViewProps) {
  const [cursor, setCursor] = useState<string | null>(null)
  const [direction, setDirection] = useState('NEXT')
  const query = usePaginationQuery<CursorPage>('cursor', `${buildParams(filters, { cursor, direction, limit: filters.size })}&revision=${revision}`)
  const page = query.envelope?.pagination
  const decoded = useMemo(() => decodeCursor(cursor ?? page?.nextCursor), [cursor, page?.nextCursor])
  const controls = <div className="space-y-3">
    <div className="flex gap-2"><button className={button} disabled={!page?.prevCursor} onClick={() => { setCursor(page?.prevCursor ?? null); setDirection('PREV') }}>Previous Page</button>
      <button className={button} disabled={!page?.nextCursor} onClick={() => { setCursor(page?.nextCursor ?? null); setDirection('NEXT') }}>Next Page</button></div>
    <div className="rounded-lg bg-slate-950 p-3 text-xs"><div className="mb-2 font-semibold text-cyan-300">Decoded Cursor Inspector</div>
      <code className="block break-all text-slate-400">{cursor ?? 'Initial request (no cursor)'}</code>
      <pre className="mt-2 text-slate-300">{JSON.stringify(decoded, null, 2)}</pre></div>
  </div>
  return <ViewShell title="Cursor pagination" description="Opaque, HMAC-authenticated tuple cursors navigate a live feed without COUNT(*)." controls={controls}
    envelope={query.envelope} url={query.result?.url} loading={query.loading} error={query.error} />
}
