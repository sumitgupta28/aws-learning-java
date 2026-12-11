import { Activity, Database, Server } from 'lucide-react'
import type { ClusterStatus, ShardStatus } from './types'

function ShardCard({ shard }: { shard: ShardStatus }) {
  const statusStyle =
    shard.status === 'PRIMARY'
      ? 'bg-emerald-100 text-emerald-800 ring-emerald-600/20'
      : shard.status === 'TARGET / DUAL-WRITE'
        ? 'bg-amber-100 text-amber-800 ring-amber-600/20'
        : 'bg-slate-100 text-slate-600 ring-slate-500/20'

  return (
    <article className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
      <div className="flex items-start justify-between gap-2">
        <div className="flex items-center gap-2">
          <div className="rounded-lg bg-slate-100 p-2 text-slate-700">
            <Database size={17} />
          </div>
          <h3 className="font-semibold text-slate-900">{shard.shardId}</h3>
        </div>
        <span className={`rounded-full px-2 py-1 text-[10px] font-semibold ring-1 ring-inset ${statusStyle}`}>
          {shard.status}
        </span>
      </div>
      <div className="mt-4 flex items-end justify-between">
        <div>
          <p className="text-2xl font-semibold tabular-nums text-slate-900">{shard.rowCount.toLocaleString()}</p>
          <p className="text-xs text-slate-500">user profiles</p>
        </div>
        <p className="text-sm font-medium text-slate-600">{shard.sharePercentage.toFixed(1)}% share</p>
      </div>
      <div className="mt-3 h-1.5 overflow-hidden rounded-full bg-slate-100">
        <div className="h-full rounded-full bg-indigo-500 transition-all" style={{ width: `${shard.sharePercentage}%` }} />
      </div>
      <div className="mt-4">
        <p className="mb-1.5 text-[10px] font-semibold uppercase tracking-wider text-slate-400">Sample user IDs</p>
        <div className="flex min-h-6 flex-wrap gap-1">
          {shard.sampleUserIds.length ? (
            shard.sampleUserIds.map((id) => (
              <span key={id} className="rounded bg-slate-100 px-1.5 py-0.5 font-mono text-[10px] text-slate-600">
                {id}
              </span>
            ))
          ) : (
            <span className="text-xs text-slate-400">No rows on this node</span>
          )}
        </div>
      </div>
    </article>
  )
}

export default function ShardTopology({ cluster }: { cluster: ClusterStatus | null }) {
  const byId = new Map(cluster?.shards.map((shard) => [shard.shardId, shard]) ?? [])
  const shardIds = ['pg-shard-1', 'pg-shard-2', 'pg-shard-3', 'pg-shard-4']

  return (
    <section className="space-y-3">
      <div className="flex items-center justify-between">
        <div>
          <h2 className="font-semibold text-slate-900">Cluster topology</h2>
          <p className="text-xs text-slate-500">
            {cluster
              ? `Ring v${cluster.topology.version} · ${cluster.topology.mode.replace('_', ' ')}`
              : 'Connecting to the cluster…'}
          </p>
        </div>
        <span className="flex items-center gap-1.5 text-xs text-emerald-700">
          <Activity size={14} /> 1s live polling
        </span>
      </div>
      <div className="grid gap-3 sm:grid-cols-2 xl:grid-cols-4">
        {shardIds.map((id) => {
          const shard = byId.get(id)
          return shard ? (
            <ShardCard key={id} shard={shard} />
          ) : (
            <div key={id} className="h-52 animate-pulse rounded-xl border border-slate-200 bg-slate-100" />
          )
        })}
      </div>
      {!cluster && (
        <div className="flex items-center gap-2 text-xs text-slate-500">
          <Server size={14} /> Start the backend and four PostgreSQL containers to populate shard metrics.
        </div>
      )}
    </section>
  )
}
