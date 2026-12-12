# search-pagination-type: REST + GraphQL pagination workbench

A full-stack reference application that runs **Offset**, **Page**, signed **Cursor**, **Keyset/Seek**, and **Time-based**
pagination over REST, plus a selection-driven GraphQL API, against the same realistic PostgreSQL dataset. The backend
seeds 100,000 order transactions with Flyway and returns execution time, generated SQL hints, `COUNT(*)` visibility, and
PostgreSQL `EXPLAIN ANALYZE` summaries. The React 19 workbench exposes deep-page controls, live inserts, decoded cursors,
an editable GraphQL Explorer, raw JSON, and side-by-side benchmarks.

## Decision: problem / alternatives / chosen approach

- **Problem:** Pagination examples usually demonstrate only request shapes, hiding the database scan cost, live-update
  drift, timestamp collisions, and cursor integrity concerns that matter in production.
- **Alternatives:** Use one generic endpoint, use an in-memory database, or show static latency numbers. Those approaches
  do not make PostgreSQL planning or real pagination behavior observable.
- **Chosen approach:** Execute five dedicated query plans over a 100,000-row PostgreSQL dataset. Use direct SQL for
  exact LIMIT/OFFSET and tuple-seek behavior, Spring Data `Pageable` for the page endpoint, and HMAC-authenticated
  Base64URL cursor tokens. Attach consistent diagnostics to every response and inspect them in a developer UI.

```mermaid
flowchart LR
    UI[React 19 workbench :5179] -->|REST /api/v1/transactions| API[Spring Boot :8099]
    UI -->|GraphQL POST /graphql| API
    API --> FLYWAY[Flyway V1 V2 V3]
    API -->|JPA Page / JDBC pagination| DB[(PostgreSQL 16)]
    DB --> SEED[100,000 order transactions]
    API --> DIAG[SQL hint + timing + EXPLAIN ANALYZE]
    DIAG --> UI
```

```
browser (:5179) ──Vite proxy /api + /graphql──► pagination-backend (:8099)
                                      ├─ REST + GraphQL resolvers share filters and mutations
                                      ├─ Spring Data Page: SELECT + COUNT(*)
                                      ├─ JDBC: LIMIT/OFFSET, tuple cursor, id seek, time seek
                                      └─ PostgreSQL (:5432) + Flyway migrations
```

## Layout

| Path | Contents |
|---|---|
| `docker-compose.yml` | PostgreSQL 16 and the packaged backend |
| `pagination-backend/` | Java 21, Spring Boot 3.5, Gradle Groovy DSL API |
| `pagination-backend/src/main/resources/db/migration/` | Explicit schema, index, and deterministic 100,000-row seed migrations |
| `frontend/` | React 19, TypeScript, Vite, Tailwind CSS developer workbench |
| `spec.md` | Original functional and architectural specification |
| `search-pagination-types.md` | Concept summary and comparison of pagination approaches |
| `graphql.md` | GraphQL schema, capabilities, diagnostics, and implementation guide |

## Ports

| Component | Container / application port | Host port |
|---|---:|---:|
| React/Vite frontend | 5179 | **5179** |
| pagination-backend | 8099 | **8099** |
| PostgreSQL | 5432 | **5432** (override with `POSTGRES_HOST_PORT`) |

These ports avoid the other demos in this repository. If `5432` is already in use, run Compose with
`POSTGRES_HOST_PORT=5433` (the backend container still connects to PostgreSQL on its container port).

## Prerequisites

Docker with Compose v2. JDK 21 and Node 20+ are needed only for running Gradle or Vite directly.

## Run it locally with Docker

All commands start in `search-pagination-type/`.

### 1. Start PostgreSQL and build the backend

```bash
docker compose up -d --build
docker compose ps
```

The backend waits for PostgreSQL to become healthy. Flyway then creates `order_transactions`, builds the search/keyset/time
indexes, and inserts 100,000 deterministic rows. Initial startup can take a little longer while the seed runs.

Check readiness:

```bash
curl -fsS http://localhost:8099/actuator/health
curl -fsS http://localhost:8099/api/v1/transactions/offset?offset=0\&limit=3 | jq
```

Swagger UI is available at <http://localhost:8099/swagger-ui/index.html> and the OpenAPI document at
<http://localhost:8099/v3/api-docs>. GraphQL accepts `POST http://localhost:8099/graphql`; use the **GraphQL Explorer** tab
for editable queries, variables, field selection, filters, and diagnostics.

### 2. Start the frontend

```bash
cd frontend
npm install
npm run dev
```

Open <http://localhost:5179>. The Vite proxy forwards `/api` to the backend, so no frontend environment file is required.

## Try the five strategies

```bash
# Direct LIMIT/OFFSET; inspect a deliberately deep request
curl -sG 'http://localhost:8099/api/v1/transactions/offset' \
  --data-urlencode 'offset=90000' --data-urlencode 'limit=20' | jq

# One-indexed Spring Data Page/COUNT(*) pagination
curl -sG 'http://localhost:8099/api/v1/transactions/page' \
  --data-urlencode 'page=4501' --data-urlencode 'pageSize=20' | jq

# Signed opaque cursor; pass pagination.nextCursor back with direction=NEXT
curl -sG 'http://localhost:8099/api/v1/transactions/cursor' \
  --data-urlencode 'limit=20' | tee /tmp/cursor-page.json | jq '.pagination'
NEXT_CURSOR=$(jq -r '.pagination.nextCursor' /tmp/cursor-page.json)
curl -sG 'http://localhost:8099/api/v1/transactions/cursor' \
  --data-urlencode "cursor=$NEXT_CURSOR" --data-urlencode 'direction=NEXT' | jq

# Indexed id seek with no OFFSET or COUNT(*)
curl -sG 'http://localhost:8099/api/v1/transactions/keyset' \
  --data-urlencode 'sinceId=90000' --data-urlencode 'limit=20' | jq

# Time window; continue with nextBeforeTimestamp as endTime and nextTieBreakerId
curl -sG 'http://localhost:8099/api/v1/transactions/time' \
  --data-urlencode "startTime=$(date -u -v-24H '+%Y-%m-%dT%H:%M:%SZ')" \
  --data-urlencode 'limit=20' | jq

# Insert a newest row to observe offset drift against stable cursor/seek positions
curl -i -X POST http://localhost:8099/api/v1/transactions/simulate-insert
```

### Try GraphQL

```bash
curl -s http://localhost:8099/graphql \
  -H 'Content-Type: application/json' \
  -d '{"query":"query { transactions(filter: { categories: [CLOUD], statuses: [COMPLETED] }, first: 5) { edges { cursor node { id customerEmail amount createdAt } } pageInfo { hasNextPage endCursor } totalCount diagnostics { executionTimeMs queryStrategy countQueryExecuted selectedColumns } } }"}' | jq
```

The schema supports:

- Connection-style `first`/`after` and `last`/`before` cursor pagination
- Offset and keyset pagination through `searchTransactions(pagination: ...)`
- Multi-value category/status filters, amount ranges, keyword search, and time ranges
- Client-selected fields mapped to projection-aware SQL
- Optional `totalCount`, explicitly showing `COUNT(*)` overhead
- Signed cursors, raw SQL hints, resolver/database timing, and `EXPLAIN ANALYZE`
- `simulateTransactionInsert` mutations

Every REST response has this shape:

```json
{
  "data": [],
  "pagination": {},
  "diagnostics": {
    "executionTimeMs": 12,
    "queryStrategy": "CURSOR_TUPLE",
    "generatedSqlHint": "SELECT ... WHERE (created_at, id) < (...) ...",
    "countQueryExecuted": false,
    "explainAnalyze": ["Index Scan using ..."]
  }
}
```

## Develop without containers

Start only PostgreSQL with Compose, or point the application at a PostgreSQL 16 server:

```bash
docker compose up -d postgres
cd pagination-backend
./gradlew bootRun
```

In a second terminal:

```bash
cd frontend
npm install
npm run dev
```

The backend defaults to `jdbc:postgresql://localhost:5432/pagination_lab` with `pagination` / `pagination`. Override any
of these values with `SPRING_DATASOURCE_URL`, `SPRING_DATASOURCE_USERNAME`, and `SPRING_DATASOURCE_PASSWORD`.

## Tests and builds

```bash
cd pagination-backend
./gradlew test bootJar
# PaginationApiIT uses Testcontainers PostgreSQL and skips automatically when Docker is unavailable

cd ../frontend
npm run build
npm test
```

Backend coverage includes HMAC cursor round-trips, tamper rejection, all five REST response contracts, GraphQL connection
contracts, deep offset metadata, keyset boundaries, time metadata, and simulated inserts. The UI build is also the
TypeScript strict-mode type-check gate.

## Configuration

| Variable | Component | Purpose |
|---|---|---|
| `SPRING_DATASOURCE_URL` | backend | PostgreSQL JDBC URL |
| `SPRING_DATASOURCE_USERNAME` / `PASSWORD` | backend | PostgreSQL credentials |
| `PAGINATION_CURSOR_SECRET` | backend | HMAC-SHA256 cursor signing key; replace outside local development |
| `PAGINATION_EXPLAIN_ANALYZE` | backend | `true` runs PostgreSQL plan analysis for each response; `false` disables it |
| `CORS_ALLOWED_ORIGINS` | backend | Comma-separated allowed UI origins |
| `SERVER_PORT` | backend | Default `8099` |
| `POSTGRES_HOST_PORT` | Compose | Host mapping for PostgreSQL, default `5432` |
| `VITE_API_BASE_URL` | frontend | Optional explicit backend base URL; empty uses the Vite proxy |

## Reset the dataset

```bash
docker compose down -v
docker compose up -d --build
```

Flyway recreates the schema and re-seeds all 100,000 rows. A plain `docker compose down` preserves the PostgreSQL volume.

## Design notes and known gaps

- Offset and numbered page queries become more expensive at deep positions because PostgreSQL still scans or inspects
  skipped rows. Both are appropriate for random page jumps, but both use a `COUNT(*)` and can drift after live inserts.
- Cursor and keyset queries fetch `limit + 1` rows to determine continuation and do not run `COUNT(*)`.
- Cursor tokens encode `{ createdAt, id, direction }` as Base64URL JSON and carry an HMAC-SHA256 signature; changing the
  payload without the secret returns HTTP 400.
- Time windows use `(created_at, id)` as a composite descending boundary so equal timestamps do not duplicate or miss rows.
- `EXPLAIN ANALYZE` actually executes the request a second time for observability. Keep it enabled for the learning demo;
  production diagnostics should be sampled, authorization-protected, and latency-budgeted.
- The API is intentionally unauthenticated and the simulated insert endpoint is unrestricted; both are lab behaviors,
  not production security defaults.
- The Compose stack intentionally starts PostgreSQL and the backend. The React workbench runs with Vite for fast
  development and strict TypeScript builds.
