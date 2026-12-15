import { Navigate, NavLink, Route, Routes } from 'react-router-dom'
import FintechPage from './pages/FintechPage'
import TicketingPage from './pages/TicketingPage'

function BrandMark() {
  return (
    <div className="grid h-10 w-10 place-items-center rounded-xl bg-cyan-400 text-slate-950 shadow-lg shadow-cyan-400/20">
      <svg viewBox="0 0 24 24" className="h-6 w-6" fill="none" stroke="currentColor" strokeWidth="2">
        <path d="M5 4h5v16H5zM14 4h5v7h-5zM14 15h5v5h-5z" />
      </svg>
    </div>
  )
}

function Navigation() {
  const linkClass = ({ isActive }) => `nav-link ${isActive ? 'nav-link-active' : ''}`
  return (
    <header className="sticky top-0 z-30 border-b border-white/10 bg-slate-950/85 backdrop-blur-xl">
      <div className="mx-auto flex max-w-7xl items-center justify-between px-4 py-4 sm:px-6 lg:px-8">
        <NavLink to="/fintech" className="flex items-center gap-3" aria-label="Bloom and Cuckoo Lab home">
          <BrandMark />
          <div>
            <p className="text-base font-bold tracking-tight text-white">Bloom & Cuckoo</p>
            <p className="text-[10px] font-semibold uppercase tracking-[0.24em] text-slate-500">Interactive lab</p>
          </div>
        </NavLink>
        <nav className="flex items-center gap-1 rounded-xl border border-white/10 bg-white/[0.04] p-1" aria-label="Primary">
          <NavLink to="/fintech" className={linkClass}>Fintech</NavLink>
          <NavLink to="/ticketing" className={linkClass}>Ticketing</NavLink>
        </nav>
      </div>
    </header>
  )
}

export default function App() {
  return (
    <div className="min-h-screen bg-slate-950 text-slate-100">
      <Navigation />
      <main className="mx-auto max-w-7xl px-4 py-10 sm:px-6 lg:px-8 lg:py-14">
        <Routes>
          <Route path="/" element={<Navigate to="/fintech" replace />} />
          <Route path="/fintech" element={<FintechPage />} />
          <Route path="/ticketing" element={<TicketingPage />} />
          <Route path="*" element={<Navigate to="/fintech" replace />} />
        </Routes>
      </main>
      <footer className="border-t border-white/5 px-4 py-6 text-center text-xs text-slate-600">
        Probabilistic data structures, deterministic outcomes.
      </footer>
    </div>
  )
}
