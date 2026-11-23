import type { Order } from '../api/types'
import { formatTime, shortId, statusClass } from '../utils/format'

interface Props {
  orders: Order[] | null
  error: string | null
}

export default function OrdersTable({ orders, error }: Props) {
  return (
    <section className="card">
      <h2>Orders</h2>
      <p className="description">PENDING until the payment listener consumes the event from SQS, then PAID.</p>
      {error && <div className="alert error">{error}</div>}
      {orders && orders.length === 0 && <p className="muted">No orders yet.</p>}
      {orders && orders.length > 0 && (
        <table>
          <thead>
            <tr>
              <th>Order</th>
              <th>ISBN</th>
              <th>Price</th>
              <th>Status</th>
              <th>Created</th>
              <th>Updated</th>
            </tr>
          </thead>
          <tbody>
            {orders.map((o) => (
              <tr key={o.orderId}>
                <td>
                  <code title={o.orderId}>{shortId(o.orderId)}</code>
                </td>
                <td>{o.bookIsbn}</td>
                <td>{o.price.toFixed(2)}</td>
                <td>
                  <span className={statusClass(o.status)}>{o.status}</span>
                </td>
                <td>{formatTime(o.createdAt)}</td>
                <td>{formatTime(o.updatedAt)}</td>
              </tr>
            ))}
          </tbody>
        </table>
      )}
    </section>
  )
}
