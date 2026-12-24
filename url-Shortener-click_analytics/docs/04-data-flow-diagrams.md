# Phase 0: Data Flow Diagrams

These flows describe proposed behavior, including failure boundaries, not completed implementation. See
[design](./02-design-document.md) for contracts and consistency guarantees.

## Decision: problem / alternatives / chosen approach

- **Problem:** Management updates, cached redirects and analytics operate at different speeds and failure rates.
- **Alternatives:** Synchronous distributed transactions or treat every origin request as one click.
- **Chosen approach:** Commit an outbox with the authoritative change, serve bounded cached projections, and
  process viewer logs asynchronously with replay-safe aggregation.

## Write path: create, update and expire

```mermaid
sequenceDiagram
    autonumber
    actor Tenant
    participant UI as React dashboard
    participant API as Control plane API
    participant DB as PostgreSQL
    participant Scheduler as Expiration scheduler
    participant Worker as Outbox worker
    participant DDB as DynamoDB
    participant Edge as Nginx or CloudFront
    Tenant->>UI: Create or edit link
    UI->>API: Authenticated tenant-scoped request
    API->>API: Validate membership, role, URL and version
    API->>DB: Commit link version and outbox snapshot atomically
    DB-->>API: Committed
    API-->>UI: 201 or updated DTO
    Note over UI,Edge: Success means authoritative commit, not completed projection or cache invalidation.
    opt Expiration becomes due
        Scheduler->>DB: Disable due link and insert new outbox version atomically
    end
    Worker->>DB: Lease available outbox item
    Worker->>DDB: Conditional versioned projection or tombstone
    alt Projection succeeds or newer version already exists
        DDB-->>Worker: Applied or safely superseded
        Worker->>Edge: Request path invalidation where supported
        Worker->>DB: Record outcome and complete or retry
    else Projection dependency failure
        DDB-->>Worker: Error
        Worker->>DB: Retry with backoff and record failure
    end
    Note over Worker,Edge: Invalidations are asynchronous, and local may rely on TTL. Older versions never overwrite newer ones.
```

If projection or invalidation fails, the worker retries and alerts; no distributed transaction includes DynamoDB or
the cache. A separate expiration check at redirect time works even when the scheduler is delayed. During a projection
outage or client-side `301` caching, revocation can be delayed beyond the edge TTL.

## Read path: cache hit, miss and asynchronous click processing

```mermaid
sequenceDiagram
    autonumber
    actor Visitor
    participant Edge as CloudFront or Nginx
    participant Origin as Redirect service
    participant DDB as DynamoDB
    participant Logs as Viewer access logs
    participant Landing as S3 landing or local collector
    participant Queue as Queue
    participant Lambda as Batch normalizer Lambda
    participant Archive as S3 normalized archive
    Visitor->>Edge: GET /shortCode
    alt Cached valid redirect
        Edge-->>Visitor: 301 or 302 and Location, cache HIT
    else Cache miss
        Edge->>Origin: GET /shortCode
        Origin->>DDB: Get projection
        DDB-->>Origin: Link or missing
        alt Active and unexpired
            Origin-->>Edge: Redirect and bounded shared TTL
            Edge-->>Visitor: 301 or 302 and Location, cache MISS
        else Missing, disabled or expired
            Origin-->>Edge: 404 no-store
            Edge-->>Visitor: 404 no-store
        end
    end
    Edge-->>Logs: Record viewer request asynchronously, including hits
    Logs-->>Landing: Deliver log batch, potentially delayed or lost
    Landing-->>Queue: Notify object or local equivalent
    Queue->>Lambda: Batch notification with retries
    Lambda->>DDB: Resolve immutable short code to tenant and link
    Lambda->>Lambda: Select eligible GET redirects and remove sensitive fields
    Lambda->>Archive: Write idempotent date-partitioned events
    Note over Logs,Archive: Best-effort source logs prevent exact counts and guaranteed real-time freshness.
```

Only viewer `GET` responses with status 301 or 302 count. `HEAD`, errors and origin diagnostic events do not count.
The log contains a record for each logged viewer request, not merely each origin request; coalesced requests are not
inferred from origin counts. Log delivery and asynchronous processing are off the response critical path.

## Analytics read and visualization path

```mermaid
sequenceDiagram
    autonumber
    participant Archive as S3 normalized archive
    participant Queue as Queue or local adapter
    participant Worker as Aggregate worker
    participant DB as PostgreSQL aggregates
    actor Tenant
    participant UI as React dashboard
    participant API as Analytics API
    Archive-->>Queue: Object notification
    Queue->>Worker: Deliver notification, at least once
    Worker->>Archive: Read normalized events
    Worker->>DB: Atomically deduplicate event and update aggregates
    Tenant->>UI: Choose tenant, date range and optional link
    UI->>API: Authenticated analytics requests
    API->>API: Verify membership, role and query bounds
    API->>DB: Read tenant-scoped aggregates and ingestion state
    DB-->>API: Counts, dimensions and watermark
    opt Normalized raw event inspection
        API->>Archive: Bounded scan, filter by tenant before return
        Archive-->>API: Normalized candidate events
    end
    API-->>UI: Data, pagination and freshness or explicit error
    UI-->>Tenant: Charts, tables and partial/freshness warning
```

The ingestion watermark indicates processing progress only; it cannot prove that the edge delivered every request.
When raw-event scanning or optional dimensions are unsupported, return an explicit error or unavailable state,
not data from another tenant or a false zero.
