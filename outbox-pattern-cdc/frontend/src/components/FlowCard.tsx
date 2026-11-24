/** Static explanation of the CDC pipeline; there is no outbox table to show in this variant. */
export default function FlowCard() {
  return (
    <section className="card">
      <h2>How the event travels</h2>
      <div className="flow">
        <span className="step app">POST /api/orders</span>
        <span className="arrow">→</span>
        <span className="step">
          <code>cdc_orders</code> put
        </span>
        <span className="arrow">→</span>
        <span className="step">DynamoDB Stream (INSERT)</span>
        <span className="arrow">→</span>
        <span className="step">EventBridge Pipe (filter + input template)</span>
        <span className="arrow">→</span>
        <span className="step">SQS</span>
        <span className="arrow">→</span>
        <span className="step app">PaymentListener → PAID</span>
      </div>
      <p className="description">
        The service writes only the order. The table's stream is the outbox, and the Pipe is the relay: no outbox
        table, no scheduler, no second write. The listener dedupes on the stream record's <code>eventID</code>.
      </p>
    </section>
  )
}
