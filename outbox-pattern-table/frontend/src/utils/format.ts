import type { OrderStatus, OutboxEventStatus } from '../api/types'

/** "in 42s", "due now", "3m ago" for an epoch-seconds timestamp relative to `nowMs`. */
export function relativeTime(epochSeconds: number, nowMs: number = Date.now()): string {
  const diff = Math.round(epochSeconds - nowMs / 1000)
  if (Math.abs(diff) <= 1) return 'due now'
  const abs = Math.abs(diff)
  const text = abs < 60 ? `${abs}s` : abs < 3600 ? `${Math.floor(abs / 60)}m ${abs % 60}s` : `${Math.floor(abs / 3600)}h`
  return diff > 0 ? `in ${text}` : `${text} ago`
}

export function formatTime(iso: string): string {
  return new Date(iso).toLocaleTimeString()
}

/** First 8 chars of a UUID; enough to tell rows apart. */
export function shortId(id: string): string {
  return id.slice(0, 8)
}

export function statusClass(status: OrderStatus | OutboxEventStatus): string {
  return `status status-${status.toLowerCase()}`
}
