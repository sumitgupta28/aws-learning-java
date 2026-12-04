import type { Order } from '../types'
import { formatMoney } from '../utils/money'
import StatusBadge from './StatusBadge'
import { PRODUCTS } from '../data/products'

const PRODUCT_NAMES = new Map(PRODUCTS.map((p) => [p.productId, p.name]))

interface Props {
  orders: Order[]
  loading: boolean
  refreshingId: string | null
  onReload: () => void
  onRefreshOrder: (orderId: string) => void
}

export default function OrderHistory({ orders, loading, refreshingId, onReload, onRefreshOrder }: Props) {
  return (
    <section aria-labelledby="history-heading">
      <div className="mb-3 flex items-center justify-between">
        <h2 id="history-heading" className="text-lg font-semibold text-slate-900">
          Order history
        </h2>
        <button
          type="button"
          onClick={onReload}
          disabled={loading}
          className="rounded-md border border-slate-300 bg-white px-3 py-1 text-sm hover:bg-slate-50 disabled:opacity-50"
        >
          {loading ? 'Loading…' : 'Reload'}
        </button>
      </div>
      {orders.length === 0 ? (
        <p className="text-sm text-slate-500">{loading ? 'Loading orders…' : 'No orders yet.'}</p>
      ) : (
        <ul className="space-y-3">
          {orders.map((o) => (
            <li key={o.orderId} className="rounded-xl border border-slate-200 bg-white p-4 text-sm shadow-sm">
              <div className="flex flex-wrap items-center gap-2">
                <StatusBadge status={o.status} />
                <span className="font-mono text-xs text-slate-500">{o.orderId}</span>
                <span className="ml-auto font-semibold tabular-nums">{formatMoney(o.totalAmount, o.currency)}</span>
                <button
                  type="button"
                  onClick={() => onRefreshOrder(o.orderId)}
                  disabled={refreshingId === o.orderId}
                  aria-label={`Refresh order ${o.orderId}`}
                  className="rounded-md border border-slate-300 px-2 py-0.5 text-xs hover:bg-slate-50 disabled:opacity-50"
                >
                  {refreshingId === o.orderId ? 'Refreshing…' : 'Refresh'}
                </button>
              </div>
              <dl className="mt-2 grid grid-cols-2 gap-x-4 gap-y-1 text-xs text-slate-600 sm:grid-cols-3">
                <Field label="Created" value={new Date(o.createdAt).toLocaleString()} />
                <Field label="Simulation" value={o.simulationMode} />
                <Field label="Transaction" value={o.transactionId ?? '—'} mono />
                <div>
                  <dt className="text-slate-400">Payment attempts</dt>
                  <dd className={o.paymentAttempts > 1 ? 'font-semibold text-amber-700' : ''}>
                    {o.paymentAttempts}
                    {o.paymentAttempts > 1 && (
                      <span className="ml-1 rounded bg-amber-100 px-1 py-0.5 text-[10px] uppercase">retried</span>
                    )}
                  </dd>
                </div>
                <Field label="Payment latency" value={o.paymentLatencyMs != null ? `${o.paymentLatencyMs} ms` : '—'} />
                <Field label="Payment method" value={o.paymentMethodToken} mono />
              </dl>
              {o.failureReason && <p className="mt-2 text-xs text-rose-700">Failure: {o.failureReason}</p>}
              <ul className="mt-2 text-xs text-slate-500">
                {o.items.map((i) => (
                  <li key={i.productId}>
                    {i.quantity} × {PRODUCT_NAMES.get(i.productId) ?? i.productId} @ {formatMoney(i.unitPrice, o.currency)} = {formatMoney(i.lineTotal, o.currency)}
                  </li>
                ))}
              </ul>
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}

function Field({ label, value, mono }: { label: string; value: string; mono?: boolean }) {
  return (
    <div className="min-w-0">
      <dt className="text-slate-400">{label}</dt>
      <dd className={`truncate ${mono ? 'font-mono' : ''}`}>{value}</dd>
    </div>
  )
}
