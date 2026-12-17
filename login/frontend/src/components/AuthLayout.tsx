import type { ReactNode } from 'react'
import { Link, NavLink } from 'react-router-dom'

export function AuthLayout({ children }: { children: ReactNode }) {
  return (
    <main className="relative min-h-screen overflow-hidden bg-slate-950 px-4 py-8 text-slate-100 sm:px-6">
      <div className="pointer-events-none absolute -left-28 top-0 h-80 w-80 rounded-full bg-cyan-500/15 blur-3xl" />
      <div className="pointer-events-none absolute -right-24 bottom-0 h-96 w-96 rounded-full bg-indigo-500/15 blur-3xl" />
      <div className="relative mx-auto max-w-6xl">
        <header className="mb-10 flex items-center justify-between gap-4">
          <Link to="/login" className="flex items-center gap-3 font-semibold tracking-tight">
            <span className="grid size-10 place-items-center rounded-xl bg-cyan-400 font-black text-slate-950" aria-hidden="true">I</span>
            <span>Identity Portal</span>
          </Link>
          <nav aria-label="Account navigation" className="flex rounded-full border border-slate-800 bg-slate-900/70 p-1">
            <NavLink to="/login" className={({ isActive }) => `rounded-full px-4 py-2 text-sm font-medium ${isActive ? 'bg-slate-700 text-white' : 'text-slate-400 hover:text-white'}`}>Sign in</NavLink>
            <NavLink to="/register" className={({ isActive }) => `rounded-full px-4 py-2 text-sm font-medium ${isActive ? 'bg-slate-700 text-white' : 'text-slate-400 hover:text-white'}`}>Register</NavLink>
          </nav>
        </header>
        <div className="grid items-center gap-10 lg:grid-cols-[1.05fr_0.95fr]">
          <section className="hidden max-w-xl lg:block" aria-label="Security introduction">
            <p className="mb-5 text-sm font-bold uppercase tracking-[0.28em] text-cyan-300">Secure access</p>
            <h1 className="text-5xl font-black leading-[1.05] tracking-tight text-white">One trusted identity for every request.</h1>
            <p className="mt-6 max-w-lg text-lg leading-8 text-slate-400">Short-lived access credentials, rotating refresh sessions, and privacy-first account controls keep your data protected.</p>
            <ul className="mt-8 space-y-3 text-sm text-slate-300" aria-label="Security features">
              <li>✓ In-memory access token handling</li>
              <li>✓ Secure, HttpOnly refresh sessions</li>
              <li>✓ Silent token renewal</li>
            </ul>
          </section>
          <section className="mx-auto w-full max-w-lg rounded-3xl border border-slate-800 bg-slate-900/80 p-6 shadow-2xl shadow-black/30 backdrop-blur sm:p-9">{children}</section>
        </div>
      </div>
    </main>
  )
}
