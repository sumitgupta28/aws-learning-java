import type { Transaction } from '../api/types'

export type TransactionColumn = keyof Transaction

const defaultColumns: TransactionColumn[] = ['id', 'customerEmail', 'category', 'status', 'amount', 'createdAt']
const labels: Record<TransactionColumn, string> = {
  id: 'ID', publicId: 'Public ID', customerEmail: 'Customer', category: 'Category',
  status: 'Status', amount: 'Amount', description: 'Description', createdAt: 'Created',
}

export function TransactionsTable({ rows, loading, columns = defaultColumns }: {
  rows: Transaction[]
  loading: boolean
  columns?: TransactionColumn[]
}) {
  const visibleColumns = columns.filter((column) => rows.some((row) => Object.hasOwn(row, column)))
  const effectiveColumns = visibleColumns.length ? visibleColumns : columns

  return <div className="overflow-x-auto rounded-xl border border-slate-800 bg-slate-950/40">
    <table className="w-full min-w-[760px] text-left text-sm">
      <thead className="bg-slate-900 text-xs uppercase tracking-wider text-slate-400">
        <tr>{effectiveColumns.map((column) =>
          <th className="px-4 py-3" key={column}>{labels[column]}</th>)}</tr>
      </thead>
      <tbody className="divide-y divide-slate-800">
        {rows.map((row, index) => <tr key={row.id ?? `${index}-${String(row.publicId ?? '')}`} className="transition hover:bg-slate-900/70">
          {effectiveColumns.map((column) => <td className="px-4 py-3" key={column}>{renderCell(column, row[column])}</td>)}
        </tr>)}
        {!rows.length && <tr><td className="px-4 py-12 text-center text-slate-500" colSpan={effectiveColumns.length}>
          {loading ? 'Executing query…' : 'No transactions match these filters.'}
        </td></tr>}
      </tbody>
    </table>
  </div>
}

function renderCell(column: TransactionColumn, value: Transaction[TransactionColumn]) {
  if (value === undefined || value === null) return '—'
  if (column === 'id') return <span className="font-mono text-cyan-300">#{value}</span>
  if (column === 'customerEmail' || column === 'description') return <span className="block max-w-64 truncate">{String(value)}</span>
  if (column === 'category') return <span className="text-slate-300">{String(value)}</span>
  if (column === 'status') return <span className={`rounded-full px-2 py-1 text-xs ${
    value === 'COMPLETED' ? 'bg-emerald-500/10 text-emerald-300' :
    value === 'FAILED' ? 'bg-rose-500/10 text-rose-300' : 'bg-amber-500/10 text-amber-300'}`}>{String(value)}</span>
  if (column === 'amount') return `$${Number(value).toFixed(2)}`
  if (column === 'createdAt') return <span className="text-xs text-slate-400">{new Date(String(value)).toLocaleString()}</span>
  return String(value)
}
