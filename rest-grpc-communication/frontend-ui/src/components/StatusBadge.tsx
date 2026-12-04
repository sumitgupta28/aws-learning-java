import type { OrderStatus } from '../types'

const STYLES: Record<OrderStatus, string> = {
  PENDING: 'bg-amber-100 text-amber-800 ring-amber-200',
  CONFIRMED: 'bg-emerald-100 text-emerald-800 ring-emerald-200',
  FAILED: 'bg-rose-100 text-rose-800 ring-rose-200',
}

export default function StatusBadge({ status }: { status: OrderStatus }) {
  return (
    <span className={`rounded-full px-2 py-0.5 text-xs font-semibold ring-1 ${STYLES[status] ?? 'bg-slate-100 text-slate-700'}`}>
      {status}
    </span>
  )
}
