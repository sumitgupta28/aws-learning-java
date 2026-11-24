import type { Order, OrderStatus } from '../api/types'

export function formatTime(iso: string): string {
  return new Date(iso).toLocaleTimeString()
}

/** First 8 chars of a UUID; enough to tell rows apart. */
export function shortId(id: string): string {
  return id.slice(0, 8)
}

export function statusClass(status: OrderStatus): string {
  return `status status-${status.toLowerCase()}`
}

/**
 * Time from the order write to the listener marking it PAID, i.e. stream + Pipe + SQS + listener latency.
 * "–" while still PENDING.
 */
export function timeToPaid(order: Pick<Order, 'status' | 'createdAt' | 'updatedAt'>): string {
  if (order.status !== 'PAID') return '–'
  const ms = new Date(order.updatedAt).getTime() - new Date(order.createdAt).getTime()
  return ms < 1000 ? `${ms} ms` : `${(ms / 1000).toFixed(1)} s`
}
