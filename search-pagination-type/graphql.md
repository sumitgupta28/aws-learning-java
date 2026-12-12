# GraphQL Capabilities for the Pagination Workbench

This document describes how GraphQL can extend the pagination lab beyond REST. The goal is to demonstrate GraphQL's
flexible field selection, typed filters, connection-based cursor pagination, diagnostics, and mutation support while
continuing to use the same PostgreSQL transaction dataset.

## Recommended scope

Add a **GraphQL Explorer** tab to the workbench with:

- Editable GraphQL query and variables panels
- A strategy selector for cursor, keyset, or offset pagination
- Shared transaction search and filter controls
- Field-selection checkboxes
- GraphQL response and error viewers
- SQL, timing, selected-column, and `COUNT(*)` diagnostics

The primary learning objective should be **selection-driven performance**: selecting fewer GraphQL fields should produce
fewer projected database columns, while filtering, sorting, and pagination remain server-side.

## 1. Flexible field selection

Allow users to select only the fields required by a view. For example:

```graphql
query SearchTransactions($filter: TransactionFilter, $page: ConnectionInput!) {
  transactions(filter: $filter, page: $page) {
    edges {
      cursor
      node {
        id
        customerEmail
        category
        status
        amount
        createdAt
      }
    }
    pageInfo {
      hasNextPage
      hasPreviousPage
      startCursor
      endCursor
    }
    diagnostics {
      executionTimeMs
      queryStrategy
      selectedColumns
    }
  }
}
```

Use field-selection controls for:

- `id` and `publicId`
- `customerEmail`
- `category` and `status`
- `amount` and `description`
- `createdAt`
- Optional diagnostics and total count

This demonstrates that the GraphQL response shape is controlled by the client rather than by a fixed REST DTO.

## 2. Search and filter input

Expose a strongly typed filter input:

```graphql
input TransactionFilter {
  keyword: String
  categories: [TransactionCategory!]
  statuses: [TransactionStatus!]
  minAmount: BigDecimal
  maxAmount: BigDecimal
  createdAfter: DateTime
  createdBefore: DateTime
}
```

Recommended UI controls include:

- Customer email or keyword search
- Multiple category selection
- Multiple status selection
- Minimum and maximum amount inputs
- Start and end time inputs
- Sort field and direction controls
- Optional advanced mode with `AND` / `OR` filter groups

The schema should use enums for category and status values so clients receive schema validation and autocomplete.

## 3. Connection-style cursor pagination

Use the Relay-style connection pattern as the primary GraphQL pagination model:

```graphql
transactions(first: 20, after: "encoded-cursor")
transactions(last: 20, before: "encoded-cursor")
```

The connection should return:

- `edges`, with a cursor and transaction node for each edge
- `pageInfo.hasNextPage` and `pageInfo.hasPreviousPage`
- `pageInfo.startCursor` and `pageInfo.endCursor`
- Optional `totalCount`

Requesting `totalCount` should be explicit because it introduces a `COUNT(*)` query. The diagnostics panel can compare
cursor responses with and without `totalCount` enabled.

A second advanced mode can support offset and keyset strategies through a discriminated pagination input:

```graphql
input PaginationInput {
  strategy: PaginationStrategy!
  first: Int
  after: String
  offset: Int
  sinceId: ID
}
```

## 4. Fragments and conditional fields

Demonstrate fragments and GraphQL directives in the query editor:

```graphql
query TransactionList($includeDescription: Boolean!) {
  transactions(first: 20) {
    edges {
      node {
        ...TransactionSummary
        description @include(if: $includeDescription)
      }
    }
  }
}

fragment TransactionSummary on OrderTransaction {
  id
  customerEmail
  status
  amount
}
```

An **Include details** toggle can enable description, public ID, and future nested customer or order information.

## 5. Aliases for side-by-side comparison

Aliases make it possible to compare strategy results in one GraphQL request:

```graphql
query Compare($first: Int = 20) {
  offsetResults: searchTransactions(
    pagination: { strategy: OFFSET, offset: 0, limit: $first }
  ) {
    ...TransactionSummary
  }

  cursorResults: transactions(first: $first) {
    edges {
      node {
        ...TransactionSummary
      }
    }
  }
}
```

The UI can compare:

- Result equality
- Database execution time
- Response payload size
- Whether `COUNT(*)` ran
- Number of selected columns
- Generated SQL strategy

## 6. GraphQL diagnostics

Expose request-specific diagnostics in the GraphQL schema:

```graphql
type QueryDiagnostics {
  executionTimeMs: Long!
  resolverTimeMs: Long!
  databaseTimeMs: Long!
  queryStrategy: String!
  requestedFieldCount: Int!
  selectedColumns: [String!]!
  generatedSqlHint: String!
  explainAnalyze: [String!]!
  countQueryExecuted: Boolean!
}
```

The workbench diagnostics drawer should display:

- GraphQL query and variables
- HTTP `POST` body
- GraphQL `errors` and `extensions`
- Resolver and database timings
- Requested fields and selected SQL columns
- Raw response JSON
- SQL hints and `EXPLAIN ANALYZE` summaries

## 7. Mutations

Expose live insertion through a typed mutation:

```graphql
mutation SimulateInsert($input: SimulateTransactionInput!) {
  simulateTransactionInsert(input: $input) {
    transaction {
      id
      customerEmail
      category
      status
      amount
      createdAt
    }
  }
}
```

Example input:

```graphql
input SimulateTransactionInput {
  customerEmail: String
  category: TransactionCategory!
  status: TransactionStatus!
  amount: BigDecimal!
}
```

This allows the same workbench button to demonstrate live row shifting through either REST or GraphQL.

## 8. Advanced GraphQL demonstrations

Optional capabilities worth adding later include:

- Persisted queries for fixed dashboard operations
- Query depth and complexity limits
- Batched related resolvers and DataLoader to prevent N+1 queries
- Request tracing and resolver-level metrics
- Schema introspection and autocomplete
- Optimistic or subscription-based live transaction updates
- Union/result types for domain and validation outcomes

A subscription could demonstrate real-time inserts:

```graphql
subscription {
  transactionInserted {
    id
    category
    status
    amount
    createdAt
  }
}
```

## Suggested implementation phases

### Phase 1: Query and selection

- Add a GraphQL endpoint.
- Define transaction, enum, filter, pagination, page-info, and diagnostics types.
- Implement connection-style cursor pagination.
- Add a query/variables explorer and selected-field controls.

### Phase 2: Search and diagnostics

- Add multi-value filters, amount ranges, time ranges, and sorting.
- Add resolver/database timing and selected-column diagnostics.
- Show SQL and `COUNT(*)` behavior.

### Phase 3: Comparison and mutations

- Add aliases and multi-strategy comparison mode.
- Add `simulateTransactionInsert`.
- Add optional total count and complexity diagnostics.

### Phase 4: Production-oriented capabilities

- Add DataLoader, query complexity/depth limits, persisted queries, tracing, and subscriptions.
- Add authentication and authorization boundaries around sensitive fields and mutations.

## Recommended UI addition

Add a **GraphQL Explorer** tab after the REST strategy tabs and before **Benchmark & Compare**.

The tab should contain:

1. A pagination strategy selector: **Cursor**, **Keyset**, or **Offset**.
2. The existing global search, category, status, row-limit, and live-insert controls.
3. Additional GraphQL filters for multiple categories/statuses, amount range, and time range.
4. Checkboxes for transaction fields, diagnostics, and optional `totalCount`.
5. Editable GraphQL query and variables panels.
6. A **Run query** button and copy/share-query action.
7. A transaction table driven by the selected query fields.
8. A diagnostics panel comparing requested fields, selected SQL columns, resolver time, database time, and count-query usage.
9. Collapsible raw response, GraphQL errors, and HTTP request payload sections.

This layout should mirror the existing REST workbench while making the GraphQL-specific benefits—client-selected fields,
typed inputs, reusable fragments, and a self-documenting schema—visible to the learner.
