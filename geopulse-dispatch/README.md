# GeoPulse Dispatch

GeoPulse Dispatch is a full-stack database index laboratory for PostgreSQL 16 with PostGIS and pgvector. It seeds 12,000 venues, 150,000 dispatch orders, and 300,000 telemetry events, then provides index toggles and `EXPLAIN (ANALYZE, BUFFERS, FORMAT JSON)` telemetry in a React visualizer.

## Decision: problem / alternatives / chosen approach

- **Problem:** Spatial, temporal, and vector queries need different indexes, and their cost is hard to reason about
  without realistic data and execution plans.
- **Alternatives:** Demonstrate each query in isolation or rely only on synthetic `EXPLAIN` descriptions.
- **Chosen approach:** Seed one large, shared PostgreSQL dataset; toggle representative GiST, BRIN, B-tree, GIN,
  partial, and HNSW indexes; and inspect real `EXPLAIN ANALYZE` JSON in the UI.

```mermaid
flowchart LR
    UI[React Visualizer :5175] -->|Index DDL / Explain presets| API[Spring Boot :8098]
    API -->|JDBC| PG[(PostgreSQL 16 + PostGIS + pgvector)]
    PG --> VEN[venues 12k]
    PG --> ORD[dispatch_orders 150k]
    PG --> EVT[dispatch_events 300k]
```

## Start locally

```bash
cd geopulse-dispatch
docker compose up -d postgres
cd geopulse-dispatch-backend
./gradlew bootRun
```

Start the frontend:

```bash
cd geopulse-dispatch/geopulse-dispatch-frontend
npm install
npm run dev
```

Open:

- Visualizer: http://localhost:5175
- Backend API: http://localhost:8098
- Swagger UI: http://localhost:8098/swagger-ui/index.html

Docker Compose backend + database:

```bash
cd geopulse-dispatch
docker compose up --build -d postgres backend
```

## API examples

List index catalog:

```bash
curl http://localhost:8098/api/indexes
```

Enable an index:

```bash
curl -X POST http://localhost:8098/api/indexes/idx_orders_created_at/enable
```

Disable an index:

```bash
curl -X DELETE http://localhost:8098/api/indexes/idx_orders_created_at
```

List query presets:

```bash
curl http://localhost:8098/api/query-presets
```

Run explain presets:

```bash
curl -X POST http://localhost:8098/api/explain \
  -H 'Content-Type: application/json' \
  -d '{"preset":"time-range","parameters":{}}'

curl -X POST http://localhost:8098/api/explain \
  -H 'Content-Type: application/json' \
  -d '{"preset":"tracking-equality","parameters":{}}'

curl -X POST http://localhost:8098/api/explain \
  -H 'Content-Type: application/json' \
  -d '{"preset":"vector-similarity","parameters":{}}'
```

Before/after index comparison (example: full-text GIN):

```bash
# Before (index disabled): usually Seq Scan
curl -X DELETE http://localhost:8098/api/indexes/idx_orders_notes_gin
curl -X POST http://localhost:8098/api/explain \
  -H 'Content-Type: application/json' \
  -d '{"preset":"full-text","parameters":{}}'

# After (index enabled): Bitmap Index Scan + Bitmap Heap Scan
curl -X POST http://localhost:8098/api/indexes/idx_orders_notes_gin/enable
curl -X POST http://localhost:8098/api/explain \
  -H 'Content-Type: application/json' \
  -d '{"preset":"full-text","parameters":{}}'
```

Cluster event telemetry:

```bash
curl -X POST http://localhost:8098/api/indexes/cluster-events
```

Geospatial radius:

```bash
curl 'http://localhost:8098/api/venues/radius?longitude=-97.7431&latitude=30.2672&meters=10000&limit=100'
```

## Index catalog

The lab supports B-Tree, Hash, composite, covering, partial, GIN, GiST, HNSW, bitmap demonstrations, and physical clustering.

Hash index behavior is demonstrated by the `tracking-equality` preset and is intended for strict equality (`=`) lookups only.

Current managed index states and sizes:

```bash
curl http://localhost:8098/api/indexes
```

## Verify seed and indexes

```bash
psql 'postgresql://geopulse:geopulse@localhost:5434/geopulse' -c 'SELECT count(*) FROM venues;'
psql 'postgresql://geopulse:geopulse@localhost:5434/geopulse' -c 'SELECT count(*) FROM dispatch_orders;'
psql 'postgresql://geopulse:geopulse@localhost:5434/geopulse' -c 'SELECT count(*) FROM dispatch_events;'
psql 'postgresql://geopulse:geopulse@localhost:5434/geopulse' -c 'SELECT extname FROM pg_extension;'
```

## Stop and reset

```bash
docker compose down -v
```
