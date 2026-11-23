import { listOrders } from './api/orders'
import { listOutboxEvents } from './api/outbox'
import OrderForm from './components/OrderForm'
import OrdersTable from './components/OrdersTable'
import OutboxTable from './components/OutboxTable'
import { usePolling } from './hooks/usePolling'

const POLL_MS = 2000

export default function App() {
  const orders = usePolling(listOrders, POLL_MS)
  const outbox = usePolling(listOutboxEvents, POLL_MS)

  return (
    <div className="app">
      <header className="app-header">
        <h1>Transactional Outbox Demo</h1>
        <p className="muted">
          Order service · DynamoDB outbox table · polling relay → SQS → payment listener. Tables refresh every 2 s.
        </p>
      </header>
      <main>
        <OrderForm
          onPlaced={() => {
            orders.refresh()
            outbox.refresh()
          }}
        />
        <OutboxTable events={outbox.data} error={outbox.error} />
        <OrdersTable orders={orders.data} error={orders.error} />
      </main>
    </div>
  )
}
