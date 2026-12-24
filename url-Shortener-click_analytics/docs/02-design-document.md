# Phase 0: Design Document

Proposed architecture and contracts; no infrastructure, migrations, endpoints or behavior described here are
implemented yet. Scope and assumptions are in [requirements](./01-requirements.md).

## Decision: problem / alternatives / chosen approach

- **Problem:** Management needs relational transactions and tenant isolation, while public redirects need an
  independently scalable read path and analytics must include cache hits.
- **Alternatives:** Synchronous dual writes, querying RDS for redirects, or emitting click events only at the origin.
- **Chosen approach:** Transactional outbox plus versioned DynamoDB projection, bounded shared caching, and
  asynchronous edge-log processing. This accepts observable eventual consistency and best-effort log delivery.

## Boundaries and deployment

The control plane owns authentication, tenant membership, link lifecycle, PostgreSQL, outbox publishing and analytics
queries. The separately deployed data plane does only public lookups, expiry/status checks, redirects and diagnostic
telemetry; it never consults PostgreSQL per request. Frontend and APIs run independently. AWS uses CloudFront to a
public load balancer with private-subnet ECS services and private RDS; access from the load balancer to origins is
restricted. Local uses Compose, PostgreSQL, Nginx, Floci and separately configured services.

Package by feature, with controller -> service -> repository dependencies. Use feature-local `controller`, `service`,
`dto`, `repository`, `domain`, `exception` and other applicable packages; `domain` and `exception` fulfill the
requested model/exceptions roles while following repository architecture standards. Records are API DTOs, not JPA
entities. Use Java 21+, Spring Boot, Gradle Groovy DSL, Flyway, and structured JSON logs. No implementation is
authorized by this document.

## PostgreSQL logical schema

All IDs are UUIDs; timestamps are UTC. Foreign keys and tenant predicates apply to all tenant-owned data.

| Table | Important fields / constraints |
|---|---|
| `tenants` | `id` PK, `name`, `status`, `created_at`. |
| `users` | `id` PK, `issuer`, `subject`, unique (`issuer`, `subject`), `created_at`; do not store passwords. |
| `tenant_memberships` | (`tenant_id`, `user_id`) PK/FKs, `role` (`ADMIN`, `MEMBER`, `VIEWER`), `status`. |
| `links` | `id` PK, `tenant_id` FK, globally unique immutable `short_code`, `target_url`, `redirect_type` (301/302), `status` (ACTIVE/DISABLED), nullable `expires_at`, monotonic `version`, `created_at`, `updated_at`; unique (`tenant_id`, `id`) for composite tenant FKs. Codes and tombstones are retained permanently. |
| `outbox` | `event_id` PK, `link_id`, `link_version`, immutable projection snapshot, `created_at`, `available_at`, attempt count, lease owner/expiry, `published_at`, last error; unique (`link_id`, `link_version`). Outbox payload must not appear in logs. |
| `analytics_ingested_events` | `source`, `event_id` composite PK, `event_time`, `ingested_at`; dedup retention must cover the maximum replay window. |
| `analytics_hourly` | Tenant/link/hour plus normalized referrer, device, country, cache outcome dimensions, count and latency sum/sample count; composite key includes all dimensions, composite FK to (`tenant_id`, `id`). Unknown dimensions use explicit `unknown`. |
| `analytics_ingestion_state` | Source, processed-through watermark, last delivery/processing times, known-gap metadata and health; watermark is conservative, not proof of complete delivery. |

Indexes include tenant + creation time and tenant + code for link listing, pending outbox by availability/lease, and
analytics tenant + hour + link. Query plans, retention, cardinality limits and aggregate partitioning are validated
under load. Archive and raw-log retention are configurable; initial proposed values: quarantine 7 days, normalized
archive 90 days, aggregates 13 months, dedup records at least the maximum archive replay window. These are policy
decisions, not compliance guarantees. Keep codes reserved even if personal analytics data is deleted.

## DynamoDB projection and synchronization

Use one table with partition key `pk = CODE#{short_code}` and no sort key. Attributes: `link_id`, `tenant_id`,
`target_url`, `redirect_type`, `status`, `expires_at` (UTC epoch seconds, nullable), `version`, and `updated_at`.
Do not use DynamoDB TTL as authorization or expiry enforcement; its deletion is asynchronous and deleting tombstones
would lose the version fence. Only the projection worker writes; the redirect service reads.

1. Authenticate and authorize. In one PostgreSQL transaction lock/update the link, increment its version and insert
   an immutable outbox snapshot. Roll back both on any failure. A unique constraint arbitrates alias races.
2. A worker claims rows with a time-limited lease, writes the snapshot to DynamoDB with a conditional expression
   accepting only a missing item or a strictly lower stored version, and then requests invalidation of the exact
   `/{shortCode}` path. Mark the event complete only after both operations succeed or are known redundant.
3. A conditional failure caused by the same/newer version is success for projection; still submit the invalidation.
   Retrying after a crash is safe. Retain disabled/expired projection tombstones and never reuse a code. Back off,
   expose lag/failures, and dead-letter or quarantine poison records with an operator replay procedure.
4. A scheduled expiry worker transitions due ACTIVE rows to DISABLED with a new version and outbox snapshot. Reads
   also compare `expires_at` with the current clock, independently of worker scheduling.
5. Invalidation is asynchronous and retries may fail. Track its submission/completion separately; the 30-second
   shared-cache TTL bounds staleness **after a new projection is available**, assuming healthy caches and clocks.
   During a projection outage there is no hard end-to-end staleness bound. Never promise instantaneous revocation.

## Redirect and caching contract

On `GET` or `HEAD /{shortCode}`, read the projected item, return `404` for missing, disabled or expired records, or
return configured `301`/`302` with `Location`. Return `Cache-Control: public, max-age=0, s-maxage=N,
must-revalidate`, where `N = max(0, min(30, floor(seconds until expiry)))`; use 30 if no expiry. Nginx must be
configured to honor the shared TTL for 301 and 302; CloudFront minimum TTL must be 0 and its maximum must not exceed
30 seconds. Set `no-store` for errors, never cache 4xx/5xx, and do not serve stale responses on origin failure.
Treat `N=0` as not shared-cacheable. Disable authorization/cookie/query-string cache variation for the code-only
redirect, reject unexpected routes and never include secrets in URLs. Cache behavior and clock assumptions require
integration tests. `301` user-agent caches can outlive all of these rules.

The redirect service may publish a non-blocking diagnostic event on origin requests; it is **not** counted as a click.
CloudFront/Nginx can serve hits without invoking the origin and can coalesce misses, so origin events cannot represent
all viewers. Event publication failures increment a metric and never change redirect success.

## Analytics collection and storage

```mermaid
flowchart LR
    Viewer --> Edge[CloudFront or Nginx]
    Edge --> Origin[Redirect service on miss]
    Edge --> Logs[Viewer access logs]
    Logs --> Landing[Restricted raw-log landing]
    Landing --> Queue[SQS notifications or local adapter]
    Queue --> Lambda[Batch normalizer Lambda]
    Lambda --> Archive[(S3 normalized click archive)]
    Archive --> Aggregate[Idempotent aggregate worker]
    Aggregate --> PG[(PostgreSQL aggregates)]
    UI[Dashboard] --> API[Analytics API]
    API --> PG
    API --> Archive
```

- AWS CloudFront standard access logs are delivered asynchronously to an encrypted, private, restricted S3 landing
  prefix; local Nginx emits equivalent access logs and a non-blocking collector delivers batches. Verify log field
  availability and local Floci trigger/queue support during implementation. Logs can arrive late, duplicate or be
  missing; no count is represented as exact. Landing logs contain sensitive IP/user-agent data: deny tenant access,
  encrypt, audit, minimize access and delete on the approved short retention schedule.
- An S3 notification through SQS invokes a batch normalizer Lambda; configure retries, visibility timeout, dead-letter
  queue, idempotent object processing and alarms. Lambda selects viewer GETs with 301/302 and a valid code, derives a
  stable event ID from source plus viewer request ID, resolves the immutable code to link/tenant via DynamoDB, strips
  query strings, normalizes user agent and referrer, and drops IP. If tenant lookup fails, retry/quarantine rather than
  assign a tenant or silently discard. Country is optional from a verified trusted source; otherwise `unknown`.
- Write normalized newline-delimited JSON batches to `s3://<archive>/clicks/year=YYYY/month=MM/day=DD/` using UTC
  **event time**, with a stable source-object-derived object name so retries do not create extra objects. A batch
  spanning dates creates one object per date. Compression and metadata must be declared in object metadata. Object
  overwrite/retry and partial failures must be tested.
- Aggregate worker processes archive notifications or a local equivalent. Atomically insert each event's dedup key
  and increment the corresponding aggregate in one PostgreSQL transaction. Duplicate event IDs do not increment
  counts; retry failed transactions. Dedup retention must cover all permitted replay, and replay beyond retention
  requires a controlled rebuild, not ordinary ingestion.
- Raw inspection reads normalized archive only, never raw landing logs; enforce tenant filtering server-side before
  returning any record. Bound time span, scan volume, page size and concurrency. The API must not give tenants
  unrestricted S3 credentials or shared-object presigned URLs. Until an efficient tenant-indexed reader exists,
  return an explicit unavailable/limit error rather than cross-tenant data or partial success.
- `cacheOutcome` is `HIT`, `MISS`, or `OTHER`; derive it from actual edge log fields, including forwarded/coalesced
  requests. Never infer one origin invocation per miss. Cache-hit ratio uses HIT / (HIT + MISS), excludes OTHER, and
  displays the excluded count. Latency uses available edge request duration, not origin-only timing; report sample
  count and `null` when unavailable. Latency p95 alarm comes from edge metrics, not averages.

### Normalized event, version 1

```json
{
  "schemaVersion": 1,
  "eventId": "cloudfront:viewer-request-id",
  "occurredAt": "2026-01-02T03:04:05Z",
  "tenantId": "9dd74e3f-5f74-4719-935f-72aa80a34e00",
  "linkId": "b5159a21-08de-4e84-9c44-c5a4f8341253",
  "shortCode": "example",
  "status": 302,
  "referrerHost": "example.org",
  "device": "mobile",
  "userAgentFamily": "unknown",
  "country": "unknown",
  "cacheOutcome": "HIT",
  "edgeDurationMs": 4.2
}
```

`referrerHost` is hostname only or `unknown`; device is `desktop`, `mobile`, `tablet`, `bot`, or `unknown`.
`edgeDurationMs` may be null. Do not retain raw user agents or IP hashes by default; a separate privacy decision is
required before introducing either. `userAgentFamily` is a bounded family name or `unknown` when enrichment is not
enabled; a family breakdown requiring unavailable enrichment returns an explicit unavailable status.

## API contracts

All management and analytics routes use `/api/v1`, HTTPS in AWS and bearer tokens from a verified OIDC issuer.
Resolve tenant from authenticated membership and requested tenant context (`X-Tenant-Id`); reject absent or
unauthorized membership with 403 and never trust the header by itself. VIEWER reads, MEMBER manages links, ADMIN
manages membership. Admin provisioning details and identity provider remain approval decisions.

| Method and route | Contract |
|---|---|
| `POST /api/v1/links` | Create link. Request below; return 201, link DTO and `Location` API URI; duplicate code returns 409. |
| `GET /api/v1/links?search=&cursor=&limit=` | Tenant-scoped page `{items,nextCursor}`; limit 1..100, default 25. |
| `GET /api/v1/links/{id}` | Return tenant-owned link DTO or 404. |
| `PUT /api/v1/links/{id}` | Replace mutable fields `targetUrl`, `redirectType`, `expiresAt`; require `If-Match` version, return updated DTO + ETag; stale version 412. Code is immutable. |
| `DELETE /api/v1/links/{id}` | Soft-disable and reserve code permanently; return 204. Repeated calls are idempotent for an owned link. |
| `GET /api/v1/analytics/summary?from=&to=&linkId=` | Return totals, cache outcomes, latency summary and freshness object. `linkId` optional but tenant-validated. |
| `GET /api/v1/analytics/timeseries?from=&to=&interval=hour&linkId=` | Return UTC hourly buckets `{timestamp,clicks}` and freshness. |
| `GET /api/v1/analytics/top-links?from=&to=&limit=` | Return `{linkId,shortCode,clicks}` ordered by clicks descending then ID; limit 1..100. |
| `GET /api/v1/analytics/breakdown?from=&to=&dimension=referrer%7Cdevice%7Ccountry%7CuserAgentFamily%7CcacheOutcome&linkId=` | One dimension per request; return `{key,clicks}` items and freshness. Unsupported optional enrichment returns explicit unavailable status. |
| `GET /api/v1/analytics/events?from=&to=&linkId=&cursor=&limit=` | Bounded, tenant-filtered normalized events, stable opaque cursor and freshness; never raw landing logs. |
| `GET /{shortCode}` / `HEAD /{shortCode}` | Public redirect contract above; no tenant/auth leakage. |

Analytics times are ISO-8601 UTC, `from` inclusive and `to` exclusive; `from < to`. Proposed limits: maximum 31 days
per query and 100 events per page; defaults are the previous 24 hours ending at request time. Reject malformed or
out-of-range parameters with 400. Listing order is `createdAt DESC, id DESC`; opaque cursors encode the last sort key,
tenant and query parameters, are integrity-protected, and are rejected if mismatched.

Example create request:

```json
{"targetUrl":"https://example.org/page","customAlias":"example","redirectType":302,"expiresAt":"2027-01-02T00:00:00Z"}
```

`customAlias` and `expiresAt` may be null; codes use `[A-Za-z0-9_-]`, 4..64 characters, and reserved routes are
forbidden. Generated codes obey the same uniqueness and reservation rule. Example response:

```json
{"id":"b5159a21-08de-4e84-9c44-c5a4f8341253","shortCode":"example","shortUrl":"https://s.example.com/example","targetUrl":"https://example.org/page","redirectType":302,"status":"ACTIVE","expiresAt":"2027-01-02T00:00:00Z","version":1,"createdAt":"2026-01-02T00:00:00Z","updatedAt":"2026-01-02T00:00:00Z"}
```

Example summary response, where `null` means unavailable:

```json
{"clicks":120,"cache":{"hit":90,"miss":25,"other":5,"hitRatio":0.7826},"latency":{"meanMs":8.4,"samples":115},"freshness":{"processedThrough":"2026-01-02T03:00:00Z","lastProcessedAt":"2026-01-02T03:05:00Z","complete":false,"warning":"Edge delivery may be delayed or incomplete"}}
```

All analytic responses carry the same `freshness` object. `processedThrough` can be null and is a conservative
processing watermark, not a guarantee that every edge log exists. The ratio denominator here is 115; `other` is
excluded. Pagination contracts use `{items,nextCursor,freshness}` for events and omit freshness for link pages.
Time-series, top-links and breakdown return `{items,freshness}`.

Use RFC 9457 `application/problem+json` with `type`, `title`, `status`, `detail`, `instance`, and `traceId`;
validation errors include a bounded `errors` array of `{field,message}`. Use 400 validation, 401 unauthenticated,
403 unauthorized tenant/role, 404 missing tenant-owned resource, 409 alias conflict, 412 version mismatch, 429 rate
limit and 503 dependency/unavailable analytics. Do not include SQL, destination URLs, credentials or other tenant data
in errors.

## Frontend design

React + Vite + TypeScript + Tailwind; use a typed API client and a query cache (for example TanStack Query) for server
state and explicit loading/error/retry states. Keep tenant/date/link filters in URL state; do not persist bearer tokens
in local storage. Components: authentication/tenant shell, link list/form/confirmation, analytics filters, summary
cards, Recharts time series and breakdowns, top-links table, raw events table, and freshness/partial-data banner.
Charts use API timestamps and counts; do not interpolate missing periods as confirmed zero. Show raw normalized
records, not sensitive landing logs. Use accessible controls, tables, chart alternatives and responsive layouts.

## Observability and IAM

Propagate an incoming validated or newly generated correlation ID across API, worker and service calls; record tenant
ID only when authenticated or resolved. CloudFront viewer request IDs and Nginx request IDs identify access-log
events; do not assume they equal application trace IDs. Structured logs contain timestamp, level, service, trace,
operation, result and latency, without tokens, IPs, raw user agents or target URLs.

| Principal | Minimum intended permissions |
|---|---|
| Control-plane task | Database credentials from scoped Secrets Manager; PostgreSQL tenant-scoped access; CloudWatch log/metric writes. No direct redirect-table writes. |
| Outbox worker | Database outbox/link access; DynamoDB read/conditional update for projection table; CloudFront invalidation for its distribution; logging/metrics. |
| Redirect task | DynamoDB `GetItem` on projection table; optional bounded telemetry publisher; logging/metrics. No S3, database or DynamoDB writes. |
| CloudFront logging delivery | Write only to the designated encrypted landing prefix with the required delivery/KMS permissions. |
| Normalizer Lambda | Consume/delete queue messages; read landing prefix; get projection item; write normalized archive prefix; restricted KMS and log permissions. |
| Aggregate worker | Read archive and consume its notifications; write only analytics tables; logging/metrics. |
| Analytics API | Tenant-filtered PostgreSQL reads and bounded archive reads; never expose bucket-wide credentials to clients. |
| Terraform/deployment | Separate deployment role scoped to provisioned resources; never use runtime task roles for provisioning. |

Resolve exact service actions, KMS key policies and resource ARNs during AWS implementation. CloudWatch dashboards
include viewer and origin latency/error rate, cache hit ratio, outbox oldest age, DynamoDB throttles, Lambda failures,
queue age/DLQ, archive ingestion lag, missing-data indicators and projection/invalidation failures. Alarm on p95
`>100ms` as specified in requirements, not on means; missing data is `missing`, not healthy.

## Routing, failover and security

Route 53 hosts primary and secondary regional endpoints, each with a separate CloudFront distribution and regional
origin, using failover aliases and independent HTTPS health checks against a region-specific readiness endpoint.
Readiness checks origin ability to serve redirects and dependencies without depending on the failover hostname.
CloudFront origin failover on supported error status codes can complement DNS failover but does not detect every
failure or cover all methods. Set and test DNS TTL behavior; CloudFront aliases/certificate and Route 53 failover
configuration must be validated in AWS, not assumed from the diagram.

Use DynamoDB global tables for replicated read projections, and a separately designed RDS cross-region disaster
recovery approach. During regional partition, fence the former control-plane writer and fail closed for management
until an operator promotes the replica and establishes a single writer; asynchronous replication can lose recent
writes. Redirect data may be stale. Define actual RPO/RTO, replication, promotion, failback, backup restoration and
reconciliation in a tested runbook; DNS health checks alone provide none of these. Keep default target single-region
until the multi-region design and costs are explicitly approved.

Use least-privilege roles, private RDS/ECS subnets, TLS, network restrictions, encrypted storage, secret rotation,
tenant-aware authorization in all queries, and rate limits/WAF for abuse. Restrict redirect-origin ALB ingress to
CloudFront origin-facing traffic and authenticate origin requests; validate the exact controls and their limitations
in AWS so direct origin access cannot bypass edge protections. Validate destination schemes and hostname, but do not
claim this prevents malicious external destinations; add abuse reporting and operational controls.

## Open decisions and risks

- OIDC provider and user/tenant provisioning flow; security review before a shared deployment.
- Single versus multi-region deployment, RPO/RTO, traffic forecast, approved SLO and cost budget.
- Retention, privacy policy, country/user-agent enrichment and required raw inspection performance.
- The log-based design does not guarantee exact or truly real-time click accounting. A strict requirement would need
  a separately evaluated ingestion path and may conflict with the latency goals.
- CloudFront access-log fields/delivery latency, Lambda/queue trigger support in Floci, Nginx TTL/invalidation and
  CloudFront multi-distribution failover must be verified with executable integration tests in later phases.
