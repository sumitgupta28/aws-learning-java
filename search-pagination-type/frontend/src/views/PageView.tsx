import { useState } from 'react'
import { buildParams } from '../api/client'
import type { PagePage } from '../api/types'
import { usePaginationQuery } from '../api/usePaginationQuery'
import { ViewShell } from '../components/ViewShell'
import { button, type ViewProps } from './shared'

export function PageView({ filters, revision }: ViewProps) {
  const [page, setPage] = useState(1)
  const query = usePaginationQuery<PagePage>('page', `${buildParams(filters, { page, pageSize: filters.size })}&revision=${revision}`)
  const total = query.envelope?.pagination.totalPages ?? 1
  const pages = Array.from(new Set([1, page - 1, page, page + 1, total].filter((item) => item >= 1 && item <= total)))
  const controls = <div className="flex flex-wrap items-center gap-2">
    <button className={button} disabled={page === 1} onClick={() => setPage(1)}>First</button>
    {pages.map((item, index) => <span className="flex items-center gap-2" key={item}>
      {index > 0 && item - pages[index - 1] > 1 && <span className="text-slate-600">…</span>}
      <button className={`${button} ${item === page ? 'border-cyan-400 text-cyan-300' : ''}`} onClick={() => setPage(item)}>{item}</button>
    </span>)}
    <button className={button} disabled={page === total} onClick={() => setPage(total)}>Last</button>
    <span className="ml-auto text-sm text-slate-400">Page {page.toLocaleString()} / {total.toLocaleString()}</span>
  </div>
  return <ViewShell title="Page pagination" description="One-indexed UI pages backed by Spring Data Pageable and a COUNT(*) query." controls={controls}
    envelope={query.envelope} url={query.result?.url} loading={query.loading} error={query.error} />
}
