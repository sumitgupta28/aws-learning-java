import { ArrowDownToLine, ArrowUpFromLine, GitBranch, RefreshCw } from 'lucide-react'
import type { RoutingEvent } from './types'

function actionColor(action: string): string {
  switch (action) {
    case 'READ':
      return 'text-sky-300'
    case 'WRITE':
      return 'text-emerald-300'
    case 'DUAL-WRITE':
      return 'text-amber-300'
    case 'CUTOVER':
      return 'text-fuchsia-300'
    default:
      return 'text-slate-300'
  }
}

function actionIcon(action: string) {
  if (action === 'READ') return <ArrowDownToLine size={12} />
  if (action === 'WRITE') return <ArrowUpFromLine size={12} />
  return <GitBranch size={12} />
}

export default function RoutingAudit({ events }: { events: RoutingEvent[] }) {
  return (
    <section className="overflow-hidden rounded-xl border border-slate-800 bg-slate-950 shadow-sm">
      <div className="flex items-center justify-between border-b border-slate-800 px-4 py-3">
        <div>
          <h2 className="text-sm font-semibold text-slate-100">Live routing & migration audit</h2>
          <p className="text-[10px] text-slate-500">Most recent 50 routing events · newest first</p>
        </div>
        <span className="flex items-center gap-1.5 text-[10px] text-emerald-400">
          <RefreshCw size={12} className="animate-spin [animation-duration:3s]" /> LIVE
        </span>
      </div>
      <div className="h-72 overflow-auto p-3 font-mono text-[11px] leading-5">
        {events.length ? (
          events.map((event, index) => (
            <div key={`${event.timestamp}-${index}`} className="grid grid-cols-[72px_92px_1fr] gap-x-2 border-b border-slate-900 py-1 last:border-0 sm:grid-cols-[76px_100px_105px_1fr]">
              <time className="text-slate-500">{new Date(event.timestamp).toLocaleTimeString()}</time>
              <span className={`flex items-center gap-1 font-semibold ${actionColor(event.action)}`}>
                {actionIcon(event.action)} {event.action}
              </span>
              <span className="hidden truncate text-slate-400 sm:block">{event.userId ?? '—'}</span>
              <span className="min-w-0 truncate text-slate-300">
                {event.shardId ?? 'cluster'}
                {event.hashValue && <span className="text-slate-500"> · h={event.hashValue}</span>}
                <span className="text-slate-600"> · {event.detail}</span>
              </span>
            </div>
          ))
        ) : (
          <p className="py-8 text-center text-slate-600">Waiting for routing activity…</p>
        )}
      </div>
    </section>
  )
}
