import { ClipboardList, KeyRound, Utensils } from 'lucide-react'
import { useState } from 'react'
import AuthView from './AuthView'
import DiscoverView from './DiscoverView'
import OrdersView from './OrdersView'
import type { User, View } from './types'

const NAV: { id: View; label: string; icon: typeof Utensils }[] = [
  { id: 'discover', label: 'Discover', icon: Utensils },
  { id: 'orders', label: 'My Orders', icon: ClipboardList },
  { id: 'auth', label: 'Auth & Indexes', icon: KeyRound },
]

export default function App() {
  const [view, setView] = useState<View>('discover')
  const [user, setUser] = useState<User | null>(() => {
    const saved = localStorage.getItem('quickbite-user')
    return saved ? (JSON.parse(saved) as User) : null
  })
  const [ordersKey, setOrdersKey] = useState(0)

  const changeUser = (u: User | null) => {
    setUser(u)
    if (u) localStorage.setItem('quickbite-user', JSON.stringify(u))
    else localStorage.removeItem('quickbite-user')
  }

  return (
    <div className="min-h-screen bg-orange-50/40">
      <nav className="bg-white shadow-sm">
        <div className="mx-auto flex max-w-6xl flex-wrap items-center gap-2 px-4 py-3">
          <h1 className="mr-4 text-xl font-bold text-orange-600">QuickBite</h1>
          {NAV.map(({ id, label, icon: Icon }) => (
            <button
              key={id}
              type="button"
              onClick={() => setView(id)}
              className={`flex items-center gap-1.5 rounded-md px-3 py-2 text-sm font-medium ${
                view === id ? 'bg-orange-100 text-orange-700' : 'text-slate-600 hover:bg-slate-100'
              }`}
            >
              <Icon size={16} /> {label}
            </button>
          ))}
          <span className="ml-auto text-sm text-slate-500">{user ? user.name : 'Not signed in'}</span>
        </div>
      </nav>

      <main className="mx-auto max-w-6xl px-4 py-6">
        {view === 'discover' && (
          <DiscoverView user={user} onNeedLogin={() => setView('auth')} onOrdered={() => setOrdersKey((k) => k + 1)} />
        )}
        {view === 'orders' && <OrdersView user={user} refreshKey={ordersKey} onNeedLogin={() => setView('auth')} />}
        {view === 'auth' && <AuthView user={user} onLogin={changeUser} />}
      </main>
    </div>
  )
}
