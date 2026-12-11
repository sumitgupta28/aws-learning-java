import { Check, Circle, LoaderCircle, Play, RotateCcw, Server, Trash2, Users } from 'lucide-react'
import { useState } from 'react'
import {
  cleanup,
  cutover,
  getErrorMessage,
  prepareMigration,
  runMigration,
  seedUsers,
} from './api'
import type { ClusterStatus, PipelineStep, ScaleAction } from './types'

interface Props {
  cluster: ClusterStatus | null
  onRefresh: () => void
  onError: (message: string | null) => void
  onNotice: (message: string | null) => void
}

const STEPS: { id: PipelineStep; title: string }[] = [
  { id: 'prepare', title: 'Enable Dual-Write' },
  { id: 'migrate', title: 'Run Backfill' },
  { id: 'cutover', title: 'Atomic Cutover' },
  { id: 'cleanup', title: 'Cleanup Old Rows' },
]

export default function MigrationPanel({ cluster, onRefresh, onError, onNotice }: Props) {
  const [scaleAction, setScaleAction] = useState<ScaleAction | null>(null)
  const [selectedAddShard, setSelectedAddShard] = useState('')
  const [selectedRemoveShard, setSelectedRemoveShard] = useState('')
  const [completedStep, setCompletedStep] = useState(-1)
  const [busy, setBusy] = useState<PipelineStep | 'seed' | null>(null)

  const start = (action: ScaleAction) => {
    setScaleAction(action)
    setCompletedStep(-1)
    onError(null)
    onNotice(null)
  }

  const run = async (step: PipelineStep | 'seed', action: () => Promise<string>) => {
    setBusy(step)
    onError(null)
    onNotice(null)
    try {
      onNotice(await action())
      onRefresh()
    } catch (error) {
      onError(getErrorMessage(error))
    } finally {
      setBusy(null)
    }
  }

  const activeMigration = cluster?.topology.mode === 'DUAL_WRITE'
  const progress = cluster?.migration
  const primaryShards = cluster?.topology.primaryShards ?? []
  const inferredScaleAction = inferScaleAction(cluster)
  const effectiveScaleAction = scaleAction ?? inferredScaleAction
  const effectiveCompletedStep = completedStep >= 0
    ? completedStep
    : inferCompletedStep(cluster, effectiveScaleAction)
  const effectiveStep = effectiveCompletedStep + 1
  const addableShards = (cluster?.shards ?? [])
    .filter(shard => shard.status === 'STANDBY')
    .map(shard => shard.shardId)
  const removableShards = primaryShards
  const addShard = addableShards.includes(selectedAddShard) ? selectedAddShard : (addableShards[0] ?? '')
  const removeShard = removableShards.includes(selectedRemoveShard) ? selectedRemoveShard : (removableShards[0] ?? '')
  const canAdd = !activeMigration && addShard !== ''
  const canRemove = !activeMigration && removeShard !== '' && primaryShards.length > 1

  const handleStep = () => {
    if (!effectiveScaleAction) return
    if (effectiveStep === 0) {
      void run('prepare', async () => {
        await prepareMigration(effectiveScaleAction)
        setCompletedStep(0)
        return `Dual-write enabled for ${effectiveScaleAction.kind === 'add' ? 'adding' : 'removing'} ${effectiveScaleAction.shardId}.`
      })
    } else if (effectiveStep === 1) {
      void run('migrate', async () => {
        const result = await runMigration()
        if (result.status !== 'COMPLETED') throw new Error(result.error ?? 'Backfill did not complete')
        setCompletedStep(1)
        return `Backfill complete: scanned ${result.rowsScanned.toLocaleString()}, moved ${result.rowsMoved.toLocaleString()} rows.`
      })
    } else if (effectiveStep === 2) {
      void run('cutover', async () => {
        await cutover()
        setCompletedStep(2)
        return 'Target ring promoted atomically. Reads now use the new primary ring.'
      })
    } else if (effectiveStep === 3) {
      void run('cleanup', async () => {
        const deleted = await cleanup()
        setCompletedStep(3)
        return `Cleanup complete: deleted ${deleted.toLocaleString()} orphaned rows.`
      })
    }
  }

  const handleSeed = () =>
    void run('seed', async () => `Seeded ${await seedUsers(1000)} profiles. The topology cards are refreshing.`)

  const stepEnabled =
    (effectiveStep === 0 && !activeMigration) ||
    (effectiveStep === 1 && activeMigration && progress?.status !== 'RUNNING') ||
    (effectiveStep === 2 && activeMigration && progress?.status === 'COMPLETED') ||
    (effectiveStep === 3 && !activeMigration)

  return (
    <section className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
      <div className="flex flex-wrap items-start justify-between gap-3">
        <div>
          <h2 className="font-semibold text-slate-900">Shard migration pipeline</h2>
          <p className="text-xs text-slate-500">Online scale-out and scale-in with backfill before cutover</p>
        </div>
        <div className="flex flex-wrap gap-2">
          <button
            type="button"
            disabled={busy !== null}
            onClick={handleSeed}
            className="inline-flex items-center gap-1.5 rounded-md border border-slate-300 px-2.5 py-2 text-xs font-medium text-slate-700 hover:bg-slate-50 disabled:opacity-50"
          >
            <Users size={14} /> Seed 1,000 Users
          </button>
          <div className="flex items-center overflow-hidden rounded-md border border-indigo-200 bg-white">
            <label className="sr-only" htmlFor="add-shard">Standby shard to add</label>
            <select
              id="add-shard"
              value={addShard}
              disabled={addableShards.length === 0 || activeMigration || busy !== null}
              onChange={event => setSelectedAddShard(event.target.value)}
              className="h-8 bg-white px-2 text-xs text-slate-700 disabled:bg-slate-50 disabled:text-slate-400"
            >
              {addableShards.length === 0 && <option value="">No standby shards</option>}
              {addableShards.map(shardId => <option key={shardId} value={shardId}>{shardId}</option>)}
            </select>
            <button
              type="button"
              disabled={!canAdd || busy !== null}
              onClick={() => start({ kind: 'add', shardId: addShard })}
              className="inline-flex h-8 items-center gap-1.5 bg-indigo-600 px-2.5 text-xs font-medium text-white hover:bg-indigo-700 disabled:cursor-not-allowed disabled:opacity-40"
            >
              <Server size={14} /> Add
            </button>
          </div>
          <div className="flex items-center overflow-hidden rounded-md border border-rose-200 bg-white">
            <label className="sr-only" htmlFor="remove-shard">Primary shard to remove</label>
            <select
              id="remove-shard"
              value={removeShard}
              disabled={primaryShards.length <= 1 || activeMigration || busy !== null}
              onChange={event => setSelectedRemoveShard(event.target.value)}
              className="h-8 bg-white px-2 text-xs text-slate-700 disabled:bg-slate-50 disabled:text-slate-400"
            >
              {removableShards.map(shardId => <option key={shardId} value={shardId}>{shardId}</option>)}
            </select>
            <button
              type="button"
              disabled={!canRemove || busy !== null}
              onClick={() => start({ kind: 'remove', shardId: removeShard })}
              className="inline-flex h-8 items-center gap-1.5 border-l border-rose-200 px-2.5 text-xs font-medium text-rose-700 hover:bg-rose-50 disabled:cursor-not-allowed disabled:opacity-40"
            >
              <Trash2 size={14} /> Remove
            </button>
          </div>
        </div>
      </div>

      <div className="mt-5 grid gap-2 sm:grid-cols-4">
        {STEPS.map((item, index) => {
          const done = index <= effectiveCompletedStep
          const current = index === effectiveStep && effectiveScaleAction !== null
          return (
            <div
              key={item.id}
              className={`flex items-center gap-2 rounded-lg border p-2.5 text-xs ${
                done
                  ? 'border-emerald-200 bg-emerald-50 text-emerald-800'
                  : current
                    ? 'border-indigo-300 bg-indigo-50 text-indigo-800'
                    : 'border-slate-200 bg-slate-50 text-slate-500'
              }`}
            >
              {done ? <Check size={15} /> : current && busy === item.id ? <LoaderCircle className="animate-spin" size={15} /> : <Circle size={15} />}
              <span className="font-medium">{item.title}</span>
              <span className="ml-auto text-[10px]">{index + 1}/4</span>
            </div>
          )
        })}
      </div>

      <div className="mt-4 flex flex-wrap items-center justify-between gap-3">
        <div className="min-w-0 text-xs text-slate-500">
          {effectiveScaleAction ? (
            <>
              Selected: <strong className="text-slate-700">{effectiveScaleAction.kind === 'add' ? 'Scale out' : 'Scale in'} · {effectiveScaleAction.shardId}</strong>
              {activeMigration && progress && (
                <span className="ml-2">
                  Backfill {progress.status.toLowerCase()} · {progress.rowsScanned.toLocaleString()} scanned /{' '}
                  {progress.rowsMoved.toLocaleString()} moved
                </span>
              )}
              {progress?.status === 'FAILED' && <span className="ml-2 text-rose-600">{progress.error}</span>}
            </>
          ) : (
            'Choose a scale action to begin the four-step workflow.'
          )}
        </div>
          <div className="flex gap-2">
            {scaleAction && (
            <button
              type="button"
              onClick={() => {
                setScaleAction(null)
                setCompletedStep(-1)
              }}
              className="inline-flex items-center gap-1 rounded-md border border-slate-300 px-3 py-2 text-xs text-slate-600 hover:bg-slate-50"
            >
              <RotateCcw size={13} /> Reset selection
            </button>
            )}
          {effectiveScaleAction && effectiveStep < STEPS.length && (
            <button
              type="button"
              disabled={!stepEnabled || busy !== null}
              onClick={handleStep}
              className="inline-flex items-center gap-1.5 rounded-md bg-slate-900 px-3 py-2 text-xs font-medium text-white hover:bg-slate-800 disabled:cursor-not-allowed disabled:opacity-40"
            >
              {busy === stepName(effectiveStep) ? <LoaderCircle className="animate-spin" size={14} /> : <Play size={13} />}
              {stepButtonLabel(effectiveStep)}
            </button>
          )}
          {effectiveCompletedStep === 3 && (
            <button
              type="button"
              onClick={() => {
                setScaleAction(null)
                setCompletedStep(-1)
              }}
              className="rounded-md bg-emerald-600 px-3 py-2 text-xs font-medium text-white hover:bg-emerald-700"
            >
              Migration complete
            </button>
          )}
        </div>
      </div>
      {activeMigration && progress && (
        <div className="mt-3">
          <div className="mb-1 flex justify-between text-[10px] text-slate-500">
            <span>Backfill progress</span>
            <span>
              {progress.rowsScanned.toLocaleString()} / {progress.rowsTotal.toLocaleString()} rows
            </span>
          </div>
          <div className="h-1.5 overflow-hidden rounded-full bg-slate-100">
            <div
              className={`h-full rounded-full transition-all ${
                progress.status === 'FAILED' ? 'bg-rose-500' : 'bg-indigo-500'
              }`}
              style={{
                width: `${progress.rowsTotal === 0
                  ? progress.status === 'COMPLETED' ? 100 : 0
                  : Math.min(100, (progress.rowsScanned / progress.rowsTotal) * 100)}%`,
              }}
            />
          </div>
        </div>
      )}
    </section>
  )
}

function stepName(step: number): PipelineStep | null {
  return STEPS[step]?.id ?? null
}

function stepButtonLabel(step: number): string {
  return ['Enable Dual-Write', 'Run Backfill Migration', 'Atomic Ring Cutover', 'Cleanup Orphaned Data'][step] ?? 'Continue'
}

function inferScaleAction(cluster: ClusterStatus | null): ScaleAction | null {
  if (!cluster) {
    return null
  }
  const primary = new Set(cluster.topology.primaryShards)
  const target = new Set(cluster.topology.targetShards)
  const addedShards = cluster.topology.targetShards.filter((shardId) => !primary.has(shardId))
  const removedShards = cluster.topology.primaryShards.filter((shardId) => !target.has(shardId))
  if (addedShards.length === 1 && removedShards.length === 0) {
    return { kind: 'add', shardId: addedShards[0] }
  }
  if (removedShards.length === 1 && addedShards.length === 0) {
    return { kind: 'remove', shardId: removedShards[0] }
  }
  const preparedEvent = cluster.routingEvents.find((event) =>
    event.action === 'DUAL-WRITE'
    && Boolean(event.shardId)
    && (event.detail.includes('Scale-out prepared') || event.detail.includes('Scale-in prepared')))
  if (preparedEvent?.shardId) {
    return {
      kind: preparedEvent.detail.includes('Scale-in prepared') ? 'remove' : 'add',
      shardId: preparedEvent.shardId,
    }
  }
  return null
}

function inferCompletedStep(cluster: ClusterStatus | null, action: ScaleAction | null): number {
  if (!cluster || !action) {
    return -1
  }
  if (cluster.topology.mode === 'DUAL_WRITE') {
    return cluster.migration.status === 'COMPLETED' ? 1 : 0
  }
  if (action.kind === 'add' && cluster.topology.primaryShards.includes(action.shardId)) {
    return 2
  }
  if (action.kind === 'remove' && !cluster.topology.primaryShards.includes(action.shardId)) {
    return 2
  }
  return -1
}
