import { useState } from 'react'
import { placeOrder } from '../api/orders'
import { errorMessage } from '../api/client'
import type { Order } from '../api/types'
import { shortId } from '../utils/format'

interface Props {
  onPlaced: () => void
}

export default function OrderForm({ onPlaced }: Props) {
  const [bookIsbn, setBookIsbn] = useState('978-0134685991')
  const [price, setPrice] = useState('39.99')
  const [simulateFailure, setSimulateFailure] = useState(false)
  const [busy, setBusy] = useState(false)
  const [placed, setPlaced] = useState<Order | null>(null)
  const [error, setError] = useState<string | null>(null)

  async function handleSubmit(e: React.FormEvent) {
    e.preventDefault()
    setBusy(true)
    setError(null)
    setPlaced(null)
    try {
      const order = await placeOrder({ bookIsbn, price: Number(price), simulateFailure })
      setPlaced(order)
      onPlaced()
    } catch (err) {
      setError(errorMessage(err))
    } finally {
      setBusy(false)
    }
  }

  return (
    <section className="card">
      <h2>Place an order</h2>
      <p className="description">
        The order and an <code>OrderCreated</code> outbox event are saved in one DynamoDB transaction. Nothing is sent
        to SQS yet: the relay picks up <b>READY</b> events every 5 s and publishes them.
      </p>
      <form className="form" onSubmit={handleSubmit}>
        <label>
          Book ISBN
          <input value={bookIsbn} onChange={(e) => setBookIsbn(e.target.value)} required disabled={busy} />
        </label>
        <label>
          Price
          <input
            type="number"
            min="0.01"
            step="0.01"
            value={price}
            onChange={(e) => setPrice(e.target.value)}
            required
            disabled={busy}
          />
        </label>
        <label className="checkbox">
          <input
            type="checkbox"
            checked={simulateFailure}
            onChange={(e) => setSimulateFailure(e.target.checked)}
            disabled={busy}
          />
          Simulate SQS failure
          <span className="muted">(event retries every 60 s, DEAD after 3 attempts)</span>
        </label>
        <button className="primary" type="submit" disabled={busy}>
          {busy ? 'Placing…' : 'Place order'}
        </button>
      </form>
      {placed && (
        <div className="alert success">
          Order <code>{shortId(placed.orderId)}</code> saved as PENDING. Watch its outbox event below.
        </div>
      )}
      {error && <div className="alert error">Order failed: {error}</div>}
    </section>
  )
}
