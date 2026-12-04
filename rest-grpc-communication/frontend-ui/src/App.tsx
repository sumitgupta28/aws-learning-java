import { useCallback, useEffect, useState } from 'react'
import { getOrder, listOrders, parseProblem, placeOrder } from './api/orderClient'
import CartPanel from './components/CartPanel'
import ErrorBanner from './components/ErrorBanner'
import OrderHistory from './components/OrderHistory'
import PaymentOutcomeSelector from './components/PaymentOutcomeSelector'
import ProductCatalog from './components/ProductCatalog'
import StatusBadge from './components/StatusBadge'
import UserSwitcher from './components/UserSwitcher'
import { PRODUCTS } from './data/products'
import { USERS } from './data/users'
import type { ApiProblem, CartItem, Order, PlaceOrderRequest, Product, SimulationMode } from './types'
import { cartTotal, formatMoney } from './utils/money'

export default function App() {
  const [activeUserId, setActiveUserId] = useState(USERS[0].userId)
  const [cart, setCart] = useState<CartItem[]>([])
  const [simulationMode, setSimulationMode] = useState<SimulationMode>('APPROVE')
  const [submitting, setSubmitting] = useState(false)
  const [problem, setProblem] = useState<ApiProblem | null>(null)
  const [lastOrder, setLastOrder] = useState<Order | null>(null)
  const [orders, setOrders] = useState<Order[]>([])
  const [ordersLoading, setOrdersLoading] = useState(false)
  const [refreshingId, setRefreshingId] = useState<string | null>(null)

  const user = USERS.find((u) => u.userId === activeUserId) ?? USERS[0]

  const loadOrders = useCallback(async (userId: string, isCurrent: () => boolean = () => true) => {
    setOrdersLoading(true)
    try {
      const result = await listOrders(userId)
      if (isCurrent()) setOrders(result)
    } catch (err) {
      if (isCurrent()) setProblem(parseProblem(err))
    } finally {
      if (isCurrent()) setOrdersLoading(false)
    }
  }, [])

  // Reload history whenever the active user changes; ignore responses for a user we already switched away from.
  useEffect(() => {
    let current = true
    setOrders([])
    void loadOrders(activeUserId, () => current)
    return () => {
      current = false
    }
  }, [activeUserId, loadOrders])

  function switchUser(userId: string) {
    setActiveUserId(userId)
    setCart([])
    setProblem(null)
    setLastOrder(null)
  }

  function addToCart(product: Product, quantity: number) {
    setCart((items) => {
      const existing = items.find((i) => i.product.productId === product.productId)
      if (existing) {
        return items.map((i) =>
          i === existing ? { ...i, quantity: Math.min(i.quantity + quantity, product.stockQuantity) } : i,
        )
      }
      return [...items, { product, quantity: Math.min(quantity, product.stockQuantity) }]
    })
  }

  function updateQuantity(productId: string, quantity: number) {
    if (!Number.isFinite(quantity)) return
    setCart((items) =>
      items.map((i) =>
        i.product.productId === productId
          ? { ...i, quantity: Math.min(Math.max(Math.trunc(quantity), 1), i.product.stockQuantity) }
          : i,
      ),
    )
  }

  function removeFromCart(productId: string) {
    setCart((items) => items.filter((i) => i.product.productId !== productId))
  }

  async function submitOrder() {
    if (cart.length === 0 || submitting) return
    const request: PlaceOrderRequest = {
      userId: user.userId,
      items: cart.map((i) => ({ productId: i.product.productId, quantity: i.quantity, unitPrice: i.product.unitPrice })),
      totalAmount: cartTotal(cart),
      currency: 'USD',
      paymentMethodToken: user.defaultPaymentMethod,
      simulationMode,
    }
    setSubmitting(true)
    setProblem(null)
    setLastOrder(null)
    try {
      const order = await placeOrder(request)
      setLastOrder(order)
      setCart([])
    } catch (err) {
      // Keep the cart so the user can retry with another outcome; the FAILED order is persisted server-side.
      setProblem(parseProblem(err))
    } finally {
      setSubmitting(false)
    }
    await loadOrders(user.userId)
  }

  async function refreshOrder(orderId: string) {
    setRefreshingId(orderId)
    try {
      const fresh = await getOrder(orderId)
      setOrders((list) => list.map((o) => (o.orderId === orderId ? fresh : o)))
    } catch (err) {
      setProblem(parseProblem(err))
    } finally {
      setRefreshingId(null)
    }
  }

  const inCart = Object.fromEntries(cart.map((i) => [i.product.productId, i.quantity]))

  return (
    <div className="min-h-screen">
      <header className="bg-slate-900 text-white">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-3 px-6 py-4">
          <div>
            <h1 className="text-xl font-semibold">gRPC Shop</h1>
            <p className="text-xs text-slate-400">REST → order-service → gRPC → payment-service</p>
          </div>
          <UserSwitcher users={USERS} activeUserId={activeUserId} onChange={switchUser} />
        </div>
      </header>

      <main className="mx-auto grid max-w-7xl gap-6 px-6 py-6 lg:grid-cols-[1fr_380px]">
        <div className="space-y-6">
          {problem && <ErrorBanner problem={problem} onDismiss={() => setProblem(null)} />}
          {lastOrder && (
            <div role="status" className="rounded-xl border border-emerald-200 bg-emerald-50 p-4 text-sm text-emerald-900">
              <div className="flex items-center gap-2">
                <StatusBadge status={lastOrder.status} />
                <span className="font-semibold">Order placed: {formatMoney(lastOrder.totalAmount, lastOrder.currency)}</span>
              </div>
              <p className="mt-1 text-xs">
                Transaction <span className="font-mono">{lastOrder.transactionId ?? '—'}</span> · {lastOrder.paymentAttempts}{' '}
                attempt(s) · {lastOrder.paymentLatencyMs ?? '—'} ms
              </p>
            </div>
          )}
          <ProductCatalog products={PRODUCTS} inCart={inCart} onAdd={addToCart} />
          <OrderHistory
            orders={orders}
            loading={ordersLoading}
            refreshingId={refreshingId}
            onReload={() => void loadOrders(activeUserId)}
            onRefreshOrder={(id) => void refreshOrder(id)}
          />
        </div>

        <aside className="space-y-4 lg:sticky lg:top-6 lg:self-start">
          <CartPanel items={cart} onUpdateQuantity={updateQuantity} onRemove={removeFromCart} />
          <section aria-labelledby="checkout-heading" className="rounded-xl border border-slate-200 bg-white p-4 shadow-sm">
            <h2 id="checkout-heading" className="text-lg font-semibold text-slate-900">
              Checkout
            </h2>
            <dl className="mt-2 space-y-1 text-xs text-slate-600">
              <div className="flex justify-between gap-2">
                <dt>Customer</dt>
                <dd className="text-right">
                  {user.fullName} · {user.email}
                </dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt>Ship to</dt>
                <dd className="text-right">
                  {user.shippingAddress.line1}, {user.shippingAddress.city} {user.shippingAddress.postalCode}
                </dd>
              </div>
              <div className="flex justify-between gap-2">
                <dt>Payment method</dt>
                <dd className="font-mono">{user.defaultPaymentMethod}</dd>
              </div>
            </dl>
            <div className="mt-4">
              <PaymentOutcomeSelector value={simulationMode} onChange={setSimulationMode} disabled={submitting} />
            </div>
            <button
              type="button"
              onClick={() => void submitOrder()}
              disabled={cart.length === 0 || submitting}
              className="mt-4 w-full rounded-lg bg-indigo-600 px-4 py-2.5 font-medium text-white hover:bg-indigo-500 disabled:cursor-not-allowed disabled:bg-slate-300"
            >
              {submitting ? 'Placing order…' : `Place Order${cart.length ? ` · ${formatMoney(cartTotal(cart))}` : ''}`}
            </button>
          </section>
        </aside>
      </main>
    </div>
  )
}
