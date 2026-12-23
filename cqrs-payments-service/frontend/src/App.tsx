import { NavLink, Navigate, Route, Routes } from "react-router-dom";
import { PaymentsPage } from "./pages/PaymentsPage";
import { TransactionsPage } from "./pages/TransactionsPage";

export default function App() {
  return (
    <div className="min-h-screen text-ink">
      <header className="border-b border-ink/10 bg-cream/80 backdrop-blur-xl">
        <div className="mx-auto flex max-w-7xl flex-wrap items-center justify-between gap-5 px-5 py-5 lg:px-8">
          <div>
            <p className="eyebrow">PostgreSQL · Transactional outbox · CQRS</p>
            <p className="mt-1 text-xl font-black tracking-tight">CQRS Payment Console</p>
          </div>
          <nav className="flex items-center gap-2" aria-label="Primary navigation">
            <NavLink to="/transactions" className={({ isActive }) => isActive ? "nav-link nav-link-active" : "nav-link"}>
              Post transaction
            </NavLink>
            <NavLink to="/payments" className={({ isActive }) => isActive ? "nav-link nav-link-active" : "nav-link"}>
              View payments
            </NavLink>
          </nav>
        </div>
      </header>

      <main className="mx-auto max-w-7xl px-5 py-8 lg:px-8 lg:py-10">
        <Routes>
          <Route path="/" element={<Navigate to="/transactions" replace />} />
          <Route path="/transactions" element={<TransactionsPage />} />
          <Route path="/payments" element={<PaymentsPage />} />
          <Route path="*" element={<Navigate to="/transactions" replace />} />
        </Routes>
      </main>
    </div>
  );
}
