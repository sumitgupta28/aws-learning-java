import { listOrders } from './api/orders'
import FlowCard from './components/FlowCard'
import OrderForm from './components/OrderForm'
import OrdersTable from './components/OrdersTable'
import { usePolling } from './hooks/usePolling'

const POLL_MS = 1000

export default function App() {
  const orders = usePolling(listOrders, POLL_MS)

  return (
    <div className="app">
      <header className="app-header">
        <h1>Transactional Outbox Demo (CDC)</h1>
        <p className="muted">
          Order service · DynamoDB Streams · EventBridge Pipe → SQS → payment listener. Orders refresh every second.
        </p>
      </header>
      <main>
        <FlowCard />
        <OrderForm onPlaced={orders.refresh} />
        <OrdersTable orders={orders.data} error={orders.error} />
      </main>
    </div>
  )
}
