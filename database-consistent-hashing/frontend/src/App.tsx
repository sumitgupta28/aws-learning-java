import { AlertCircle, Boxes, CircleHelp, Radio } from 'lucide-react'
import { useState } from 'react'
import MigrationPanel from './MigrationPanel'
import ProfileTester from './ProfileTester'
import RoutingAudit from './RoutingAudit'
import ShardTopology from './ShardTopology'
import TrafficSimulator from './TrafficSimulator'
import { useClusterStatus } from './useClusterStatus'

export default function App() {
  const { cluster, error: clusterError, refresh } = useClusterStatus()
  const [notice, setNotice] = useState<string | null>(null)
  const [operationError, setOperationError] = useState<string | null>(null)

  const messages = [clusterError, operationError].filter((message): message is string => Boolean(message))

  return (
    <div className="min-h-screen bg-slate-100">
      <header className="sticky top-0 z-10 border-b border-slate-800 bg-slate-950 text-white shadow-lg">
        <div className="mx-auto flex max-w-[1500px] items-center justify-between gap-4 px-4 py-3 sm:px-6">
          <div className="flex items-center gap-3">
            <div className="rounded-lg bg-indigo-500 p-2">
              <Boxes size={20} />
            </div>
            <div>
              <h1 className="text-sm font-bold tracking-wide">ShardLab</h1>
              <p className="text-[10px] text-slate-400">PostgreSQL consistent hashing console</p>
            </div>
          </div>
          <div className="hidden items-center gap-2 rounded-full border border-slate-700 bg-slate-900 px-3 py-1.5 text-[10px] text-slate-300 sm:flex">
            <span className={`h-1.5 w-1.5 rounded-full ${cluster ? 'animate-pulse bg-emerald-400' : 'bg-amber-400'}`} />
            {cluster ? 'Cluster connected' : 'Connecting'}
            {cluster && <span className="ml-1 border-l border-slate-700 pl-2 font-mono">v{cluster.topology.version}</span>}
          </div>
          <span className="hidden rounded-md border border-slate-800 px-2.5 py-1.5 font-mono text-[10px] text-slate-400 md:block">
            API · localhost:8080
          </span>
        </div>
      </header>

      <main className="mx-auto max-w-[1500px] space-y-5 px-4 py-5 sm:px-6">
        <div className="flex flex-wrap items-end justify-between gap-3">
          <div>
            <p className="text-xs font-semibold uppercase tracking-[0.16em] text-indigo-600">Operations overview</p>
            <h2 className="mt-1 text-2xl font-bold tracking-tight text-slate-900">Distributed profile cluster</h2>
            <p className="mt-1 text-sm text-slate-500">
              Observe shard ownership, migrate data online, and exercise routed profile traffic.
            </p>
          </div>
          <div className="flex items-center gap-1.5 rounded-lg border border-slate-200 bg-white px-3 py-2 text-xs text-slate-600 shadow-sm">
            <Radio size={14} className="text-emerald-600" />
            <span>{cluster?.topology.mode === 'DUAL_WRITE' ? 'Dual-write active' : 'Normal routing'}</span>
          </div>
        </div>

        {messages.length > 0 && (
          <div role="alert" className="flex items-start gap-2 rounded-lg border border-rose-200 bg-rose-50 p-3 text-sm text-rose-800">
            <AlertCircle size={17} className="mt-0.5 shrink-0" />
            <div>
              <p className="font-semibold">Backend request failed</p>
              <p className="mt-0.5">{messages.join(' · ')}</p>
            </div>
          </div>
        )}
        {notice && (
          <div className="rounded-lg border border-emerald-200 bg-emerald-50 p-3 text-sm text-emerald-800">
            {notice}
            <button type="button" onClick={() => setNotice(null)} className="ml-3 font-semibold underline">
              Dismiss
            </button>
          </div>
        )}

        <ShardTopology cluster={cluster} />

        <MigrationPanel
          cluster={cluster}
          onRefresh={refresh}
          onError={setOperationError}
          onNotice={setNotice}
        />

        <div className="grid gap-5 xl:grid-cols-2">
          <ProfileTester onTrafficUser={() => refresh()} />
          <TrafficSimulator />
        </div>

        <RoutingAudit events={cluster?.routingEvents ?? []} />

        <footer className="flex items-center justify-between border-t border-slate-200 pt-4 text-[10px] text-slate-500">
          <span>ShardLab · Local development console</span>
          <span className="inline-flex items-center gap-1">
            <CircleHelp size={12} /> User writes are dual-written during migration; cutover waits for backfill.
          </span>
        </footer>
      </main>
    </div>
  )
}
