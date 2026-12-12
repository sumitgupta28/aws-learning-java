import type { Transaction } from '../api/types'

export function TransactionsTable({ rows, loading }: { rows: Transaction[]; loading: boolean }) {
  return <div className="overflow-x-auto rounded-xl border border-slate-800 bg-slate-950/40">
    <table className="w-full min-w-[760px] text-left text-sm">
      <thead className="bg-slate-900 text-xs uppercase tracking-wider text-slate-400">
        <tr>{['ID', 'Customer', 'Category', 'Status', 'Amount', 'Created'].map((label) =>
          <th className="px-4 py-3" key={label}>{label}</th>)}</tr>
      </thead>
      <tbody className="divide-y divide-slate-800">
        {rows.map((row) => <tr key={row.id} className="transition hover:bg-slate-900/70">
          <td className="px-4 py-3 font-mono text-cyan-300">#{row.id}</td>
          <td className="max-w-56 truncate px-4 py-3">{row.customerEmail}</td>
          <td className="px-4 py-3 text-slate-300">{row.category}</td>
          <td className="px-4 py-3"><span className={`rounded-full px-2 py-1 text-xs ${
            row.status === 'COMPLETED' ? 'bg-emerald-500/10 text-emerald-300' :
            row.status === 'FAILED' ? 'bg-rose-500/10 text-rose-300' : 'bg-amber-500/10 text-amber-300'}`}>{row.status}</span></td>
          <td className="px-4 py-3">${row.amount.toFixed(2)}</td>
          <td className="px-4 py-3 text-xs text-slate-400">{new Date(row.createdAt).toLocaleString()}</td>
        </tr>)}
        {!rows.length && <tr><td className="px-4 py-12 text-center text-slate-500" colSpan={6}>
          {loading ? 'Executing query…' : 'No transactions match these filters.'}
        </td></tr>}
      </tbody>
    </table>
  </div>
}
