import { useState } from 'react'
import { buildParams } from '../api/client'
import type { TimePage } from '../api/types'
import { usePaginationQuery } from '../api/usePaginationQuery'
import { ViewShell } from '../components/ViewShell'
import { button, type ViewProps } from './shared'

const toLocalInput = (date: Date) => {
  const offset = date.getTimezoneOffset() * 60_000
  return new Date(date.getTime() - offset).toISOString().slice(0, 19)
}
const toInstant = (value: string) => value ? new Date(value).toISOString() : undefined
const ago = (minutes: number) => toLocalInput(new Date(Date.now() - minutes * 60_000))

export function TimeView({ filters, revision }: ViewProps) {
  const [startTime, setStartTime] = useState(ago(60 * 24))
  const [endTime, setEndTime] = useState(toLocalInput(new Date()))
  const [tieBreakerId, setTieBreakerId] = useState<number | null>(null)
  const page = usePaginationQuery<TimePage>('time', `${buildParams(filters, {
    startTime: toInstant(startTime), endTime: toInstant(endTime), tieBreakerId, limit: filters.size,
  })}&revision=${revision}`)
  const meta = page.envelope?.pagination
  const setWindow = (minutes: number) => { setStartTime(ago(minutes)); setEndTime(toLocalInput(new Date())); setTieBreakerId(null) }
  const controls = <div className="space-y-3">
    <div className="flex flex-wrap gap-2">{[['15m', 15], ['1h', 60], ['24h', 1440], ['7d', 10080]].map(([label, minutes]) =>
      <button className={button} key={label} onClick={() => setWindow(Number(minutes))}>Last {label}</button>)}</div>
    <div className="grid gap-3 md:grid-cols-[1fr_1fr_auto]"><input className="rounded border border-slate-700 bg-slate-950 p-2 text-sm" type="datetime-local" value={startTime} onChange={(event) => { setStartTime(event.target.value); setTieBreakerId(null) }} />
      <input className="rounded border border-slate-700 bg-slate-950 p-2 text-sm" type="datetime-local" value={endTime} onChange={(event) => { setEndTime(event.target.value); setTieBreakerId(null) }} />
      <button className={button} disabled={!meta?.hasMore || !meta.nextBeforeTimestamp || !meta.nextTieBreakerId} onClick={() => {
        setEndTime(meta?.nextBeforeTimestamp ? toLocalInput(new Date(meta.nextBeforeTimestamp)) : endTime)
        setTieBreakerId(meta?.nextTieBreakerId ?? null)
      }}>Load older events</button></div>
  </div>
  return <ViewShell title="Time-based pagination" description="Composite (created_at, id) windows produce stable chronological slices even when timestamps collide." controls={controls}
    envelope={page.envelope} url={page.result?.url} loading={page.loading} error={page.error} />
}
