import { api } from './client'
import type { OutboxEvent } from './types'

export async function listOutboxEvents(): Promise<OutboxEvent[]> {
  const { data } = await api.get<OutboxEvent[]>('/outbox-events')
  return data
}
