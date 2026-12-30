import { useEffect } from 'react'
import { OrderForm } from './features/orders/OrderForm'
import { OrderList } from './features/orders/OrderList'
import { useOrders } from './features/orders/useOrders'
import { UserPanel } from './features/auth/UserPanel'
import { useSession } from './features/auth/useSession'

function App() {
  const session = useSession()
  const orders = useOrders(session.status === 'authenticated')
  const clearOrders = orders.clear
  const loginError =
    new URLSearchParams(window.location.search).get('loginError') === 'oauth2'

  useEffect(() => {
    if (session.status !== 'authenticated') {
      clearOrders()
    }
  }, [clearOrders, session.status])

  if (session.status === 'loading') {
    return (
      <main className="grid min-h-screen place-items-center bg-slate-950 px-6 text-slate-100">
        <p
          className="animate-pulse rounded-full border border-slate-700 bg-slate-900 px-5 py-3"
          role="status"
        >
          Checking your session…
        </p>
      </main>
    )
  }

  return (
    <main className="min-h-screen bg-slate-950 text-slate-100">
      <div className="mx-auto flex min-h-screen w-full max-w-6xl flex-col px-5 py-8 sm:px-8 lg:py-12">
        {loginError ? (
          <div
            className="mb-6 rounded-2xl border border-rose-900 bg-rose-950/50 px-5 py-4 text-sm text-rose-100"
            role="alert"
          >
            Sign-in failed. Clear the error by signing in again, then check the BFF logs for the
            provider error code if it repeats.
          </div>
        ) : null}
        <header className="mb-10 flex items-center justify-between gap-4 border-b border-slate-800 pb-6">
          <div>
            <p className="mb-1 text-sm font-semibold uppercase tracking-[0.24em] text-cyan-400">
              Secure orders
            </p>
            <h1 className="text-2xl font-semibold tracking-tight sm:text-3xl">
              Okta BFF Shop
            </h1>
          </div>
          <UserPanel
            status={session.status}
            user={session.user}
            error={session.error}
            onLogout={session.logout}
          />
        </header>

        {session.status === 'authenticated' ? (
          <div className="grid flex-1 gap-8 lg:grid-cols-[minmax(0,0.8fr)_minmax(0,1.4fr)]">
            <OrderForm
              submitting={orders.submitting}
              error={orders.createError}
              success={orders.success}
              onCreate={orders.create}
            />
            <OrderList
              orders={orders.orders}
              loading={orders.loading}
              error={orders.error}
              onRetry={orders.reload}
            />
          </div>
        ) : (
          <SignedOutWelcome />
        )}

        <footer className="mt-12 border-t border-slate-800 pt-5 text-sm text-slate-500">
          OAuth2 tokens remain in the BFF server session and are never exposed to browser JavaScript.
        </footer>
      </div>
    </main>
  )
}

function SignedOutWelcome() {
  return (
    <section className="mx-auto my-auto grid w-full max-w-4xl gap-8 lg:grid-cols-[1.2fr_0.8fr]">
      <div className="rounded-3xl border border-slate-800 bg-slate-900/70 p-8 shadow-2xl shadow-cyan-950/20 sm:p-12">
        <p className="mb-5 text-sm font-semibold uppercase tracking-[0.2em] text-cyan-400">
          Backend-for-Frontend
        </p>
        <h2 className="max-w-xl text-4xl font-semibold tracking-tight text-white sm:text-5xl">
          Orders behind a server-side OAuth2 session.
        </h2>
        <p className="mt-6 max-w-2xl text-lg leading-8 text-slate-400">
          Sign in with Okta, create an order, and view only the orders owned by your identity.
        </p>
      </div>
      <ol className="grid gap-4 self-stretch">
        {[
          ['01', 'Browser receives only a secure session cookie'],
          ['02', 'BFF refreshes Okta tokens on the server'],
          ['03', 'Order API validates every bearer JWT'],
        ].map(([step, description]) => (
          <li
            className="flex gap-4 rounded-2xl border border-slate-800 bg-slate-900 p-5"
            key={step}
          >
            <span className="font-mono text-sm text-cyan-400">{step}</span>
            <span className="text-sm leading-6 text-slate-300">{description}</span>
          </li>
        ))}
      </ol>
    </section>
  )
}

export default App
