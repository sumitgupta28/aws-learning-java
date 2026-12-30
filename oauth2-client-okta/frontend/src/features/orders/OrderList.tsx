import type { Order } from '../../types'

interface OrderListProps {
  orders: Order[]
  loading: boolean
  error: string | null
  onRetry: () => Promise<void>
}

export function OrderList({ orders, loading, error, onRetry }: OrderListProps) {
  return (
    <section className="rounded-3xl border border-slate-800 bg-slate-900/50 p-6 sm:p-8">
      <div className="flex items-center justify-between gap-4">
        <div>
          <p className="text-sm font-semibold uppercase tracking-[0.18em] text-cyan-400">
            Your orders
          </p>
          <h2 className="mt-2 text-2xl font-semibold text-white">Order history</h2>
        </div>
        <span className="rounded-full bg-slate-800 px-3 py-1 text-sm text-slate-300">
          {orders.length}
        </span>
      </div>

      {loading ? (
        <div className="mt-7 grid gap-3" role="status">
          {[0, 1, 2].map((item) => (
            <div
              className="h-24 animate-pulse rounded-2xl border border-slate-800 bg-slate-900"
              key={item}
            />
          ))}
          <span className="sr-only">Loading orders</span>
        </div>
      ) : error ? (
        <div className="mt-7 rounded-2xl border border-rose-900 bg-rose-950/40 p-6 text-center">
          <p className="text-sm text-rose-200" role="alert">
            {error}
          </p>
          <button
            className="mt-4 rounded-full border border-rose-700 px-4 py-2 text-sm font-semibold text-rose-100"
            type="button"
            onClick={() => void onRetry()}
          >
            Try again
          </button>
        </div>
      ) : orders.length === 0 ? (
        <div className="mt-7 rounded-2xl border border-dashed border-slate-700 p-10 text-center">
          <p className="font-medium text-slate-300">No orders yet</p>
          <p className="mt-2 text-sm text-slate-500">Create your first order with the form.</p>
        </div>
      ) : (
        <ul className="mt-7 grid gap-3">
          {orders.map((order) => (
            <li
              className="rounded-2xl border border-slate-800 bg-slate-950/70 p-5"
              key={order.id}
            >
              <div className="flex items-start justify-between gap-4">
                <div className="min-w-0">
                  <h3 className="truncate font-semibold text-slate-100">{order.item}</h3>
                  <p className="mt-1 font-mono text-xs text-slate-500">
                    {order.id.slice(0, 8)}
                  </p>
                </div>
                <span className="rounded-full bg-cyan-950 px-3 py-1 text-sm font-semibold text-cyan-300">
                  × {order.quantity}
                </span>
              </div>
              <time className="mt-4 block text-xs text-slate-500" dateTime={order.createdAt}>
                {new Intl.DateTimeFormat(undefined, {
                  dateStyle: 'medium',
                  timeStyle: 'short',
                }).format(new Date(order.createdAt))}
              </time>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}
