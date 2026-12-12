export type Transaction = {
  id: number
  publicId: string
  customerEmail: string
  category: string
  status: string
  amount: number | string
  description: string
  createdAt: string
}

export type Diagnostics = {
  executionTimeMs: number
  queryStrategy: string
  generatedSqlHint: string
  countQueryExecuted: boolean
  explainAnalyze: string[]
}

export type OffsetPage = { offset: number; limit: number; totalElements: number; hasNext: boolean; hasPrevious: boolean }
export type PagePage = { currentPage: number; pageSize: number; totalPages: number; totalElements: number; isFirst: boolean; isLast: boolean }
export type CursorPage = { nextCursor: string | null; prevCursor: string | null; hasNext: boolean; hasPrevious: boolean; limit: number }
export type KeysetPage = { lastSeenId: number | null; firstSeenId: number | null; hasMore: boolean; limit: number }
export type TimePage = { windowStart: string; windowEnd: string; nextBeforeTimestamp: string | null; nextTieBreakerId: number | null; hasMore: boolean }

export type ApiEnvelope<P> = { data: Transaction[]; pagination: P; diagnostics: Diagnostics }
export type Strategy = 'offset' | 'page' | 'cursor' | 'keyset' | 'time'
export type Filters = { search: string; category: string; status: string; size: number }
export type QueryResult = { envelope: ApiEnvelope<unknown>; url: string }

export type GraphqlDiagnostics = {
  executionTimeMs: number
  resolverTimeMs: number
  databaseTimeMs: number
  queryStrategy: string
  requestedFieldCount: number
  selectedColumns: string[]
  generatedSqlHint: string
  explainAnalyze: string[]
  countQueryExecuted: boolean
}

export type GraphqlConnection = {
  edges: { cursor: string; node: Transaction }[]
  pageInfo: {
    hasNextPage: boolean
    hasPreviousPage: boolean
    startCursor: string | null
    endCursor: string | null
  }
  totalCount: number | null
  diagnostics: GraphqlDiagnostics
}

export type GraphqlResponse<T> = {
  data?: T
  errors?: { message: string; path?: (string | number)[]; extensions?: Record<string, unknown> }[]
}
