import { useState } from 'react'
import { simulateInsert } from './api/client'
import type { Filters, Strategy } from './api/types'
import { GlobalFilters } from './components/GlobalFilters'
import { BenchmarkView } from './views/BenchmarkView'
import { CursorView } from './views/CursorView'
import { KeysetView } from './views/KeysetView'
import { OffsetView } from './views/OffsetView'
import { PageView } from './views/PageView'
import { TimeView } from './views/TimeView'
import { GraphqlView } from './views/GraphqlView'

type Tab = Strategy | 'graphql' | 'benchmark'
const tabs: [Tab, string][] = [
  ['offset', 'Offset'], ['page', 'Page'], ['cursor', 'Cursor'],
  ['keyset', 'Keyset (Seek)'], ['time', 'Time-based'], ['graphql', 'GraphQL Explorer'],
  ['benchmark', 'Benchmark & Compare'],
]

export default function App() {
  const [tab, setTab] = useState<Tab>('offset')
  const [filters, setFilters] = useState<Filters>({ search: '', category: '', status: '', size: 20 })
  const [revision, setRevision] = useState(0)
  const [inserting, setInserting] = useState(false)
  const [notice, setNotice] = useState('100,000 deterministic rows · PostgreSQL 16 · inspect every query')
  const insert = async () => {
    setInserting(true)
    try { const result = await simulateInsert(); setNotice(`Inserted transaction #${result.id}`); setRevision((value) => value + 1) }
    catch (error) { setNotice(error instanceof Error ? error.message : 'Live insert failed') }
    finally { setInserting(false) }
  }
  const viewProps = { filters, revision }
  return <main className="min-h-screen bg-ink text-slate-100">
    <header className="border-b border-slate-800 bg-slate-950/70 px-5 py-5 backdrop-blur">
      <div className="mx-auto flex max-w-[1500px] items-center justify-between"><div><div className="text-xs font-semibold uppercase tracking-[.28em] text-cyan-400">REST + GraphQL Query Workbench</div>
        <h1 className="mt-1 text-2xl font-bold">Pagination Lab</h1></div><span className="hidden text-sm text-slate-500 md:block">{notice}</span></div>
    </header>
    <div className="mx-auto max-w-[1500px] space-y-5 p-5">
      <nav className="flex gap-1 overflow-x-auto rounded-xl border border-slate-800 bg-panel p-1" aria-label="Pagination strategy">
        {tabs.map(([value, label]) => <button key={value} onClick={() => setTab(value)} aria-pressed={tab === value}
          className={`min-w-max whitespace-nowrap rounded-lg px-4 py-2 text-sm font-semibold transition focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-violet-400 ${
            tab === value
              ? 'bg-violet-600 text-white shadow-[0_0_18px_rgba(124,58,237,0.28)]'
              : 'text-slate-300 hover:bg-slate-800 hover:text-white'
          }`}>{label}</button>)}
      </nav>
      <GlobalFilters filters={filters} setFilters={setFilters} onInsert={insert} inserting={inserting} />
      {tab === 'offset' && <OffsetView {...viewProps} />}{tab === 'page' && <PageView {...viewProps} />}
      {tab === 'cursor' && <CursorView {...viewProps} />}{tab === 'keyset' && <KeysetView {...viewProps} />}
      {tab === 'time' && <TimeView {...viewProps} />}{tab === 'graphql' && <GraphqlView {...viewProps} />}
      {tab === 'benchmark' && <BenchmarkView {...viewProps} />}
    </div>
  </main>
}
