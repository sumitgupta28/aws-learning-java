import type { OutboxEvent } from '../api/types'
import { formatTime, relativeTime, shortId, statusClass } from '../utils/format'

interface Props {
  events: OutboxEvent[] | null
  error: string | null
}

export default function OutboxTable({ events, error }: Props) {
  return (
    <section className="card">
      <h2>Outbox events</h2>
      <p className="description">
        <b>READY</b> waits for the relay (every 5 s) · <b>SENT</b> published to SQS, removed by TTL after 1 day ·{' '}
        <b>DEAD</b> failed 3 times, never retried.
      </p>
      {error && <div className="alert error">{error}</div>}
      {events && events.length === 0 && <p className="muted">No outbox events yet.</p>}
      {events && events.length > 0 && (
        <table>
          <thead>
            <tr>
              <th>Event</th>
              <th>Order</th>
              <th>Type</th>
              <th>Status</th>
              <th>Attempts</th>
              <th>Next attempt</th>
              <th>GSI key</th>
              <th>Created</th>
            </tr>
          </thead>
          <tbody>
            {events.map((e) => (
              <tr key={e.eventId}>
                <td>
                  <code title={e.eventId}>{shortId(e.eventId)}</code>
                </td>
                <td>
                  <code title={e.aggregateId}>{shortId(e.aggregateId)}</code>
                </td>
                <td>{e.eventType}</td>
                <td>
                  <span className={statusClass(e.status)} title={e.lastError ?? undefined}>
                    {e.status}
                  </span>
                  {e.simulateFailure && <span className="tag">simulated failure</span>}
                </td>
                <td>{e.attempts}</td>
                <td>{e.status === 'READY' ? relativeTime(e.nextAttemptAt) : '—'}</td>
                <td>
                  <code>{e.aggregationTypeStatus}</code>
                </td>
                <td>{formatTime(e.createdAt)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </section>
  )
}
