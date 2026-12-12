import { useEffect, useMemo, useState } from 'react'
import { executeGraphql } from '../api/client'
import type { GraphqlConnection, GraphqlResponse, Transaction } from '../api/types'
import { DiagnosticsPanel } from '../components/DiagnosticsPanel'
import { TransactionsTable } from '../components/TransactionsTable'
import { button, type ViewProps } from './shared'

type GraphqlData = { transactions: GraphqlConnection }
type Strategy = 'CURSOR' | 'KEYSET' | 'OFFSET'
type Field = keyof Pick<Transaction, 'id' | 'publicId' | 'customerEmail' | 'category' | 'status' | 'amount' | 'description' | 'createdAt'>

const fieldLabels: Record<Field, string> = {
  id: 'ID', publicId: 'Public ID', customerEmail: 'Customer email', category: 'Category', status: 'Status',
  amount: 'Amount', description: 'Description', createdAt: 'Created at',
}

const defaultFields: Field[] = ['id', 'customerEmail', 'category', 'status', 'amount', 'createdAt']

function makeQuery(strategy: Strategy, fields: Field[], includeCount: boolean) {
  const selected = fields.join('\n            ')
  if (strategy === 'CURSOR') {
    return `query Transactions($filter: TransactionFilter, $sort: TransactionSort, $first: Int, $after: String) {
  transactions(filter: $filter, sort: $sort, first: $first, after: $after) {
    edges {
      cursor
      node {
            ${selected}
      }
    }
    pageInfo { hasNextPage hasPreviousPage startCursor endCursor }
    ${includeCount ? 'totalCount' : ''}
    diagnostics {
      executionTimeMs
      resolverTimeMs
      databaseTimeMs
      queryStrategy
      requestedFieldCount
      selectedColumns
      generatedSqlHint
      countQueryExecuted
      explainAnalyze
    }
  }
}`
  }

  return `query SearchTransactions($filter: TransactionFilter, $sort: TransactionSort, $pagination: PaginationInput) {
  searchTransactions(filter: $filter, sort: $sort, pagination: $pagination) {
        ${selected}
  }
}`
}

type AdvancedFilter = {
  categories: string[]
  statuses: string[]
  minAmount: string
  maxAmount: string
  createdAfter: string
  createdBefore: string
}

function defaultVariables(
  strategy: Strategy,
  filters: ViewProps['filters'],
  after: string | null,
  advanced: AdvancedFilter,
) {
  const filter = {
    keyword: filters.search || undefined,
    categories: advanced.categories.length ? advanced.categories : filters.category ? [filters.category] : undefined,
    statuses: advanced.statuses.length ? advanced.statuses : filters.status ? [filters.status] : undefined,
    minAmount: advanced.minAmount || undefined,
    maxAmount: advanced.maxAmount || undefined,
    createdAfter: advanced.createdAfter ? new Date(advanced.createdAfter).toISOString() : undefined,
    createdBefore: advanced.createdBefore ? new Date(advanced.createdBefore).toISOString() : undefined,
  }
  const sort = { field: strategy === 'KEYSET' ? 'ID' : 'CREATED_AT', direction: strategy === 'KEYSET' ? 'ASC' : 'DESC' }
  if (strategy === 'CURSOR') return { filter, sort, first: filters.size, after }
  if (strategy === 'OFFSET') return { filter, sort, pagination: { strategy: 'OFFSET', offset: 0, limit: filters.size } }
  return { filter, sort, pagination: { strategy: 'KEYSET', sinceId: '0', limit: filters.size } }
}

export function GraphqlView({ filters, revision }: ViewProps) {
  const [strategy, setStrategy] = useState<Strategy>('CURSOR')
  const [fields, setFields] = useState<Field[]>(defaultFields)
  const [includeCount, setIncludeCount] = useState(true)
  const [after, setAfter] = useState<string | null>(null)
  const [advanced, setAdvanced] = useState<AdvancedFilter>({
    categories: [], statuses: [], minAmount: '', maxAmount: '', createdAfter: '', createdBefore: '',
  })
  const [query, setQuery] = useState(() => makeQuery('CURSOR', defaultFields, true))
  const [variables, setVariables] = useState(JSON.stringify(
    defaultVariables('CURSOR', filters, null, { categories: [], statuses: [], minAmount: '', maxAmount: '', createdAfter: '', createdBefore: '' }),
    null,
    2,
  ))
  const [response, setResponse] = useState<GraphqlResponse<GraphqlData> | null>(null)
  const [payload, setPayload] = useState<{ query: string; variables: Record<string, unknown> } | null>(null)
  const [loading, setLoading] = useState(false)
  const [error, setError] = useState('')

  const connection = response?.data?.transactions
  const rows = useMemo(() => connection?.edges.map((edge) => edge.node) ?? [], [connection])
  const responseColumns = useMemo(() => {
    const supported = new Set(Object.keys(fieldLabels))
    const selectedInResponse = rows.flatMap((row) => Object.keys(row))
        .filter((column) => supported.has(column)) as Field[]
    return Array.from(new Set(selectedInResponse.length ? selectedInResponse : fields))
  }, [rows, fields])

  const rebuild = () => {
    setQuery(makeQuery(strategy, fields, includeCount))
    setVariables(JSON.stringify(defaultVariables(strategy, filters, after, advanced), null, 2))
  }

  const run = async (nextAfter = after) => {
    setLoading(true); setError('')
    try {
      const parsed = JSON.parse(variables || '{}') as Record<string, unknown>
      if (nextAfter !== after) parsed.after = nextAfter
      const result = await executeGraphql<GraphqlData>(query, parsed)
      setResponse(result.response)
      setPayload(result.payload)
      if (result.response.errors?.length) setError(result.response.errors.map((item) => item.message).join('\n'))
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'GraphQL request failed')
    } finally {
      setLoading(false)
    }
  }

  useEffect(() => { rebuild() }, [strategy, fields, includeCount, filters, advanced])
  useEffect(() => { setAfter(null) }, [filters.search, filters.category, filters.status, filters.size, revision])

  const runMutation = async () => {
    const mutation = `mutation SimulateInsert($input: SimulateTransactionInput!) {
  simulateTransactionInsert(input: $input) {
    transaction { id customerEmail category status amount createdAt }
  }
}`
    setLoading(true); setError('')
    try {
      const mutationVariables = { input: {
        category: filters.category || 'CLOUD', status: filters.status || 'COMPLETED', amount: '42.00',
        ...(filters.search ? { customerEmail: filters.search } : {}),
      } }
      const result = await executeGraphql<Record<string, unknown>>(mutation, mutationVariables)
      setPayload(result.payload)
      setResponse(result.response as GraphqlResponse<GraphqlData>)
      if (result.response.errors?.length) setError(result.response.errors.map((item) => item.message).join('\n'))
    } catch (caught) {
      setError(caught instanceof Error ? caught.message : 'GraphQL mutation failed')
    } finally { setLoading(false) }
  }

  const reset = () => {
    const emptyAdvanced = { categories: [], statuses: [], minAmount: '', maxAmount: '', createdAfter: '', createdBefore: '' }
    setStrategy('CURSOR'); setFields(defaultFields); setIncludeCount(true); setAfter(null); setResponse(null)
    setAdvanced(emptyAdvanced)
    setQuery(makeQuery('CURSOR', defaultFields, true))
    setVariables(JSON.stringify(defaultVariables('CURSOR', filters, null, emptyAdvanced), null, 2))
  }

  return <section className="space-y-4">
    <div><h2 className="text-2xl font-semibold">GraphQL Explorer</h2>
      <p className="mt-1 text-sm text-slate-400">Choose fields and inspect how the GraphQL selection maps to filters, cursors, SQL, and diagnostics.</p></div>

    <div className="grid gap-4 xl:grid-cols-[320px_1fr]">
      <aside className="space-y-4 rounded-xl border border-slate-800 bg-panel p-4">
        <label className="block text-xs font-semibold uppercase tracking-wider text-slate-400">Pagination strategy</label>
        <select className="w-full rounded-lg border border-slate-700 bg-slate-950 p-2 text-sm" value={strategy}
          onChange={(event) => { setStrategy(event.target.value as Strategy); setAfter(null); setResponse(null) }}>
          <option value="CURSOR">Cursor connection</option><option value="KEYSET">Keyset seek</option><option value="OFFSET">Offset</option>
        </select>
        <div><div className="mb-2 text-xs font-semibold uppercase tracking-wider text-slate-400">Selected transaction fields</div>
          <div className="grid grid-cols-2 gap-2">{(Object.keys(fieldLabels) as Field[]).map((field) =>
            <label className="flex items-center gap-2 text-sm text-slate-300" key={field}>
              <input type="checkbox" checked={fields.includes(field)} onChange={(event) => setFields((current) =>
                event.target.checked ? [...current, field] : current.filter((item) => item !== field))} />{fieldLabels[field]}
            </label>)}</div>
        </div>
        <div className="space-y-2 border-t border-slate-800 pt-3">
          <div className="text-xs font-semibold uppercase tracking-wider text-slate-400">Advanced GraphQL filters</div>
          <select multiple className="h-24 w-full rounded-lg border border-slate-700 bg-slate-950 p-2 text-xs" value={advanced.categories}
            onChange={(event) => setAdvanced({ ...advanced, categories: Array.from(event.target.selectedOptions, (option) => option.value) })}>
            {['ELECTRONICS', 'BOOKS', 'CLOUD', 'GROCERY'].map((value) => <option key={value}>{value}</option>)}
          </select>
          <select multiple className="h-20 w-full rounded-lg border border-slate-700 bg-slate-950 p-2 text-xs" value={advanced.statuses}
            onChange={(event) => setAdvanced({ ...advanced, statuses: Array.from(event.target.selectedOptions, (option) => option.value) })}>
            {['COMPLETED', 'PENDING', 'FAILED'].map((value) => <option key={value}>{value}</option>)}
          </select>
          <div className="grid grid-cols-2 gap-2"><input className="rounded border border-slate-700 bg-slate-950 p-2 text-xs" type="number" placeholder="Min amount" value={advanced.minAmount} onChange={(event) => setAdvanced({ ...advanced, minAmount: event.target.value })} />
            <input className="rounded border border-slate-700 bg-slate-950 p-2 text-xs" type="number" placeholder="Max amount" value={advanced.maxAmount} onChange={(event) => setAdvanced({ ...advanced, maxAmount: event.target.value })} /></div>
          <input className="w-full rounded border border-slate-700 bg-slate-950 p-2 text-xs" type="datetime-local" aria-label="Created after" value={advanced.createdAfter}
            onChange={(event) => setAdvanced({ ...advanced, createdAfter: event.target.value })} />
          <input className="w-full rounded border border-slate-700 bg-slate-950 p-2 text-xs" type="datetime-local" aria-label="Created before" value={advanced.createdBefore}
            onChange={(event) => setAdvanced({ ...advanced, createdBefore: event.target.value })} />
        </div>
        <label className="flex items-center gap-2 text-sm text-slate-300"><input type="checkbox" checked={includeCount}
          onChange={(event) => setIncludeCount(event.target.checked)} disabled={strategy !== 'CURSOR'} />Include totalCount (COUNT(*))</label>
        <div className="flex flex-wrap gap-2"><button className={button} onClick={() => void run()} disabled={loading || !fields.length}>{loading ? 'Running…' : 'Run query'}</button>
          <button className={button} onClick={() => void runMutation()} disabled={loading}>Run insert mutation</button>
          <button className={button} onClick={reset}>Reset explorer</button></div>
        {strategy === 'CURSOR' && <div className="flex gap-2"><button className={button} disabled={!connection?.pageInfo.endCursor}
          onClick={() => { const next = connection?.pageInfo.endCursor ?? null; setAfter(next); void run(next) }}>Next cursor page</button></div>}
      </aside>

      <div className="grid min-w-0 gap-4 lg:grid-cols-2">
        <label className="text-xs font-semibold uppercase tracking-wider text-slate-400">GraphQL query
          <textarea className="mt-2 h-96 w-full resize-y rounded-xl border border-slate-700 bg-slate-950 p-3 font-mono text-xs text-slate-200" value={query} onChange={(event) => setQuery(event.target.value)} />
        </label>
        <label className="text-xs font-semibold uppercase tracking-wider text-slate-400">Variables JSON
          <textarea className="mt-2 h-96 w-full resize-y rounded-xl border border-slate-700 bg-slate-950 p-3 font-mono text-xs text-slate-200" value={variables} onChange={(event) => setVariables(event.target.value)} />
        </label>
      </div>
    </div>

    {error && <div className="whitespace-pre-wrap rounded-lg border border-rose-500/30 bg-rose-500/10 p-3 text-sm text-rose-200">{error}</div>}
    {strategy === 'CURSOR' && <TransactionsTable rows={rows} loading={loading} columns={responseColumns} />}
    {strategy !== 'CURSOR' && response?.data && <pre className="max-h-96 overflow-auto rounded-xl border border-slate-800 bg-slate-950 p-4 text-xs text-slate-300">{JSON.stringify(response.data, null, 2)}</pre>}

    {connection?.diagnostics && <DiagnosticsPanel
      diagnostics={{
        ...connection.diagnostics,
        executionTimeMs: connection.diagnostics.executionTimeMs,
        generatedSqlHint: `${connection.diagnostics.generatedSqlHint}\nResolver ${connection.diagnostics.resolverTimeMs} ms · Database ${connection.diagnostics.databaseTimeMs} ms · ${connection.diagnostics.requestedFieldCount} fields · columns: ${connection.diagnostics.selectedColumns.join(', ')}`,
      }}
      url="POST /graphql"
      raw={{ payload, response }} />}

    {!connection?.diagnostics && response && <details className="rounded-xl border border-slate-800 bg-panel p-4">
      <summary className="cursor-pointer text-sm font-semibold text-cyan-300">Raw GraphQL response</summary>
      <pre className="mt-3 max-h-80 overflow-auto text-xs text-slate-300">{JSON.stringify({ payload, response }, null, 2)}</pre>
    </details>}
  </section>
}
