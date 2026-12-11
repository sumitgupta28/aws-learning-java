import { Loader2 } from 'lucide-react'
import { useEffect, useState } from 'react'
import { errorMessage, listOrders } from './api'
import type { Order, User } from './types'

interface Props {
  user: User | null
  refreshKey: number
  onNeedLogin: () => void
}

type Tab = 'preparing' | 'delivered'

export default function OrdersView({ user, refreshKey, onNeedLogin }: Props) {
  const [tab, setTab] = useState<Tab>('preparing')
  const [orders, setOrders] = useState<Order[]>([])
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState<string | null>(null)

  useEffect(() => {
    if (!user) return
    let cancelled = false
    setLoading(true)
    setError(null)
    listOrders(user.id, tab)
      .then((o) => !cancelled && setOrders(o))
      .catch((e) => !cancelled && setError(errorMessage(e)))
      .finally(() => !cancelled && setLoading(false))
    return () => {
      cancelled = true
    }
  }, [user, tab, refreshKey])

  if (!user) {
    return (
      <div className="rounded-xl bg-white p-10 text-center text-slate-600">
        <p>Log in to see your orders.</p>
        <button onClick={onNeedLogin} className="mt-3 rounded-md bg-orange-500 px-4 py-2 text-white">
          Go to login
        </button>
      </div>
    )
  }

  return (
    <div className="space-y-4">
      <div className="flex gap-2">
        {(['preparing', 'delivered'] as Tab[]).map((t) => (
          <button
            key={t}
            type="button"
            onClick={() => setTab(t)}
            className={`rounded-md px-4 py-2 text-sm font-medium ${
              tab === t ? 'bg-orange-500 text-white' : 'bg-white text-slate-700 hover:bg-orange-50'
            }`}
          >
            {t === 'preparing' ? 'Active' : 'Past'}
          </button>
        ))}
        <span className="ml-auto self-center text-sm text-slate-500">Newest first · {user.name}</span>
      </div>

      {error && (
        <p role="alert" className="rounded-md bg-red-50 p-3 text-sm text-red-700">
          {error}
        </p>
      )}

      {loading ? (
        <div className="flex items-center gap-2 text-slate-500">
          <Loader2 className="animate-spin" size={18} /> Loading orders…
        </div>
      ) : orders.length === 0 ? (
        <p className="rounded-xl bg-white p-10 text-center text-slate-500">No {tab === 'preparing' ? 'active' : 'past'} orders.</p>
      ) : (
        <ul className="space-y-3">
          {orders.map((o) => (
            <li key={o.id} className="rounded-xl bg-white p-4 shadow-sm ring-1 ring-slate-200">
              <div className="flex items-center justify-between">
                <h3 className="font-semibold text-slate-900">{o.restaurantName}</h3>
                <span
                  className={`rounded-full px-2 py-0.5 text-xs font-medium ${
                    o.status === 'preparing' ? 'bg-amber-100 text-amber-800' : 'bg-green-100 text-green-800'
                  }`}
                >
                  {o.status}
                </span>
              </div>
              <p className="mt-1 text-sm text-slate-600">{o.items.join(', ')}</p>
              <p className="mt-1 text-xs text-slate-500">
                {new Date(o.orderedAt).toLocaleString()} · ${o.total.toFixed(2)}
              </p>
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}
