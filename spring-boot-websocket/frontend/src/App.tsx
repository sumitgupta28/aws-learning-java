import { useEffect, useMemo, useState } from 'react'
import { Client, type IMessage } from '@stomp/stompjs'
import SockJS from 'sockjs-client'
import './App.css'

const API_URL = 'http://localhost:8096/api/orders'
const WS_URL = 'http://localhost:8096/ws'

type OrderStatus = 'PREPARING' | 'IN_TRANSIT' | 'DELIVERED' | 'CANCELLED'

interface Order {
  id: string
  customerName: string
  destination: string
  status: OrderStatus
  latitude: number
  longitude: number
  progress: number
  courierName: string
  updatedAt: string
}

function App() {
  const [orders, setOrders] = useState<Order[]>([])
  const [selectedId, setSelectedId] = useState<string>()
  const [customerName, setCustomerName] = useState('Jordan Lee')
  const [destination, setDestination] = useState('Mission District, San Francisco')
  const [connected, setConnected] = useState(false)

  const selected = useMemo(
    () => orders.find((order) => order.id === selectedId),
    [orders, selectedId],
  )

  useEffect(() => {
    fetch(API_URL).then((response) => response.json()).then((data: Order[]) => {
      setOrders(data)
      if (data.length && !selectedId) setSelectedId(data[0].id)
    })

    const stomp = new Client({
      webSocketFactory: () => new SockJS(WS_URL),
      reconnectDelay: 2000,
      onConnect: () => {
        setConnected(true)
        stomp.subscribe('/topic/orders', (message: IMessage) => {
          const update = JSON.parse(message.body) as Order
          setOrders((current) => {
            const exists = current.some((order) => order.id === update.id)
            return exists
              ? current.map((order) => order.id === update.id ? update : order)
              : [update, ...current]
          })
        })
      },
      onDisconnect: () => setConnected(false),
    })

    stomp.activate()
    return () => { void stomp.deactivate() }
  }, [])

  useEffect(() => {
    if (!selectedId) return
    const stomp = new Client({
      webSocketFactory: () => new SockJS(WS_URL),
      reconnectDelay: 2000,
      onConnect: () => {
        stomp.subscribe(`/topic/orders/${selectedId}`, (message: IMessage) => {
          const update = JSON.parse(message.body) as Order
          setOrders((current) => current.map((order) => order.id === update.id ? update : order))
        })
      },
    })
    stomp.activate()
    return () => { void stomp.deactivate() }
  }, [selectedId])

  async function createOrder(event: React.FormEvent) {
    event.preventDefault()
    const response = await fetch(API_URL, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ customerName, destination }),
    })
    if (response.ok) {
      const order = await response.json() as Order
      setOrders((current) => [order, ...current])
      setSelectedId(order.id)
    }
  }

  async function updateStatus(status: OrderStatus) {
    if (!selectedId) return
    await fetch(`${API_URL}/${selectedId}/status`, {
      method: 'PUT',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ status }),
    })
  }

  const courierPosition = selected ? 12 + selected.progress * 0.76 : 12

  return (
    <main className="app-shell">
      <header>
        <div>
          <p className="eyebrow">LIVE DELIVERY</p>
          <h1>Order tracking</h1>
        </div>
        <span className={connected ? 'connection connected' : 'connection'}>
          <i /> {connected ? 'Live' : 'Connecting'}
        </span>
      </header>

      <section className="content-grid">
        <aside>
          <form onSubmit={createOrder} className="create-card">
            <h2>New delivery</h2>
            <label>Customer
              <input value={customerName} onChange={(event) => setCustomerName(event.target.value)} />
            </label>
            <label>Destination
              <input value={destination} onChange={(event) => setDestination(event.target.value)} />
            </label>
            <button type="submit">Create & track</button>
          </form>

          <div className="order-list">
            {orders.map((order) => (
              <button
                key={order.id}
                className={order.id === selectedId ? 'order-row active' : 'order-row'}
                onClick={() => setSelectedId(order.id)}
              >
                <span><b>#{order.id.slice(0, 8)}</b><small>{order.customerName}</small></span>
                <em>{order.status.replace('_', ' ')}</em>
              </button>
            ))}
          </div>
        </aside>

        <section className="tracking-panel">
          {selected ? (
            <>
              <div className="map-card">
                <svg viewBox="0 0 900 420" role="img" aria-label="Delivery route map">
                  <path className="road major" d="M-20 320 C150 260 190 160 340 190 S560 330 920 100" />
                  <path className="road" d="M90 -20 C120 120 260 230 220 440" />
                  <path className="road" d="M470 -20 C430 130 590 210 560 440" />
                  <path className="road" d="M720 -20 C660 150 780 280 850 440" />
                  <path className="route" d="M80 330 C210 290 250 190 390 205 S570 320 820 100" />
                  <circle cx="80" cy="330" r="12" className="origin" />
                  <circle cx="820" cy="100" r="12" className="destination" />
                  <g style={{ transform: `translate(${courierPosition * 8}px, ${330 - selected.progress * 2.3}px)` }}>
                    <circle r="24" className="courier-pulse" />
                    <circle r="13" className="courier" />
                  </g>
                </svg>
                <div className="map-label origin-label">Restaurant</div>
                <div className="map-label destination-label">Destination</div>
              </div>

              <div className="details-card">
                <div>
                  <p className="eyebrow">ORDER #{selected.id.slice(0, 8).toUpperCase()} · {selected.status.replace('_', ' ')}</p>
                  <h2>{selected.destination}</h2>
                  <p className="courier">Courier: <b>{selected.courierName}</b></p>
                </div>
                <div className="progress-area">
                  <div className="progress-copy"><b>{Math.round(selected.progress)}%</b><span>complete</span></div>
                  <div className="progress-track"><i style={{ width: `${selected.progress}%` }} /></div>
                </div>
              </div>

              <div className="actions">
                <button onClick={() => updateStatus('IN_TRANSIT')}>Mark in transit</button>
                <button onClick={() => updateStatus('DELIVERED')} className="primary">Mark delivered</button>
                <button onClick={() => updateStatus('CANCELLED')} className="danger">Cancel</button>
              </div>
            </>
          ) : (
            <div className="empty">Create an order to start live tracking.</div>
          )}
        </section>
      </section>
    </main>
  )
}

export default App
