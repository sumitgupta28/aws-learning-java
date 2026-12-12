import type { ReactNode } from 'react'
import type { ApiEnvelope, Diagnostics } from '../api/types'
import { DiagnosticsPanel } from './DiagnosticsPanel'
import { TransactionsTable } from './TransactionsTable'

export function ViewShell<P>({ title, description, controls, envelope, url, loading, error }: {
  title: string
  description: string
  controls: ReactNode
  envelope?: ApiEnvelope<P>
  url?: string
  loading: boolean
  error: string
}) {
  return <div className="space-y-4">
    <div><h2 className="text-2xl font-semibold">{title}</h2><p className="mt-1 text-sm text-slate-400">{description}</p></div>
    <div className="rounded-xl border border-slate-800 bg-panel p-4">{controls}</div>
    {error && <div className="rounded-lg border border-rose-500/30 bg-rose-500/10 p-3 text-sm text-rose-200">{error}</div>}
    <TransactionsTable rows={envelope?.data ?? []} loading={loading} />
    <DiagnosticsPanel diagnostics={envelope?.diagnostics as Diagnostics | undefined} url={url} raw={envelope} />
  </div>
}
