# Phase 0: Requirements

This is a proposed specification, not an implemented service. The system separates tenant-owned link management from
public redirects and derives analytics asynchronously. All targets and defaults below require Phase 0 approval.

## Decision: problem / alternatives / chosen approach

- **Problem:** Redirects must remain fast while management changes, tenant isolation, and analytics remain reliable.
- **Alternatives:** Query PostgreSQL for every redirect; emit analytics only from the redirect service; or cache
  redirects and collect viewer-request logs at the edge.
- **Chosen approach:** PostgreSQL is authoritative, a transactional outbox projects link state into DynamoDB, and an
  edge cache serves redirects. Edge access logs, not origin-only events, are the source for click analytics so cache
  hits and requests collapsed by the cache are not missed.

## Functional requirements

| ID | Requirement |
|---|---|
| FR-01 | Authenticate management users and authorize every operation against their tenant membership and role. A caller never chooses its effective tenant solely by supplying an ID. |
| FR-02 | Create, retrieve, list/search, update, and disable links; support generated short codes and custom aliases. Codes are globally unique across tenants and permanently reserved after first use. |
| FR-03 | Store an HTTP or HTTPS destination, optional UTC expiration, status, and redirect type. Reject credentials in destination URLs, malformed URLs, invalid aliases, and past expiration on create/update. Do not fetch destinations server-side. |
| FR-04 | Return `302` by default; allow `301` only as an explicit tenant choice with a warning that clients may retain permanent redirects beyond server-side expiry or disablement. |
| FR-05 | Public `GET` and `HEAD /{shortCode}` return the configured `Location` while active and unexpired. `HEAD` is not counted as a click. Unknown, disabled, and expired codes return `404` without revealing tenant or status. |
| FR-06 | Changes commit to PostgreSQL with an outbox event in the same transaction. An independently retryable worker projects versioned state to DynamoDB and requests edge invalidation. |
| FR-07 | Only viewer `GET` requests receiving a redirect count as clicks, including cache hits. Analytics provide time series, top links, referrer, device, optional country, cache outcomes, and raw and aggregate inspection. |
| FR-08 | Every analytics read is tenant-scoped and date-filtered; results identify their data freshness and incomplete periods. Duplicate deliveries must not inflate counts. |
| FR-09 | Provision tenants and assign users through an administrative path or identity-provider integration; tenant lifecycle, membership and role checks are server-side. Public redirects require no login. |

### Dashboard

- Responsive React/Vite/Tailwind dashboard with typed API calls, link create/edit/disable/search, alias and expiry
  controls, and clear `301` permanence warnings.
- Tenant-scoped date-range controls, click time-series charts, top-links table, referrer and user-agent/device
  breakdowns, optional geo, cache hit/miss and redirect-latency cards, and paginated raw/aggregated inspection.
- Provide loading, empty, error, partial/freshness, access-denied and unavailable-metric states. Never silently present
  absent geo or incomplete logs as zero.

## Non-functional requirements

| Area | Proposed requirement and measurement |
|---|---|
| Latency | Targets are `<10 ms` edge-hit and `<30 ms` cache-miss server-side processing, measured separately at p95 under a documented workload. These are goals, not guaranteed end-to-end Internet or AWS service SLAs. |
| Alarm | CloudWatch alarm for redirect p95 `>100 ms`, evaluated over 5-minute periods, 2 of 3 periods; include sample count and missing-data behavior. Define edge and origin metrics separately. |
| Availability | Proposed redirect SLO: 99.9% of eligible requests per calendar month; management API 99.5%. Exclude planned maintenance only if explicitly approved; measure at the public endpoint. These are design targets, not verified guarantees. |
| Consistency | PostgreSQL is authoritative; projection and cache invalidation are eventual. With healthy workers, target projection p95 under 5 seconds and edge staleness under 30 seconds; monitor lag and alert on violations. A cache outage, stalled worker, client caching, and DNS propagation can exceed those targets. |
| Expiration | Origin rejects expired links using its clock. A shared-cache TTL is never longer than remaining lifetime at response creation; expiry correctness assumes synchronized clocks and compliant caches. Existing `301` client caches cannot be revoked. |
| Security | Enforce HTTPS in AWS, least privilege, encrypted data in transit/at rest, scoped secrets, tenant authorization, audit logs, input validation, and abuse/rate controls. Local HTTP and mocked authorization are never production security evidence. |
| Durability | Outbox delivery is at-least-once and version fenced; analytics ingestion is idempotent after a source log has been delivered. Edge logs themselves are best-effort, delayed, and can be missing. |
| Analytics freshness | Dashboard reports ingestion watermark and known gaps. CloudFront log delivery can lag by hours; therefore the AWS design is **near-real-time where delivery permits**, not a guarantee of real-time or exact counts. |
| Privacy | Do not expose raw IPs to tenant APIs or persist them in normalized events. Limit raw edge-log access/retention, encrypt and audit it, strip query strings, and document retention and deletion. |
| Operations | Emit structured JSON logs with correlation ID and tenant ID where known; observe errors, cache outcome, latency, sync lag, ingestion lag, retries and dead-letter queues. Never log credentials, authorization headers or full destination URLs. |

## Floci / AWS parity matrix

Floci service support and individual APIs must be verified in Phase 1; the entries below are planned behavior, not
claims that an untested emulator supports a particular integration.

| Capability | Local Floci / Compose | AWS | Parity or limitation |
|---|---|---|---|
| Control plane, schema, outbox | Spring Boot + PostgreSQL + Flyway | ECS/Fargate private subnets + RDS PostgreSQL | Same application and schema; HA, networking and managed operations differ. |
| Redirect lookup | Redirect service + Floci DynamoDB | Redirect service + DynamoDB | Same key/attributes and conditional-write contract, subject to emulator verification; real latency, throughput, consistency and TTL are not emulated. |
| Edge caching | Nginx with `X-Cache` and origin cache headers | CloudFront with response-header/TTL policies | Approximation only; caching, invalidation, coalescing, TLS and headers differ. |
| Click collection | Nginx access-log collector emits equivalent normalized input | CloudFront standard access logs delivered to a restricted S3 landing area | Different delivery mechanics and delays; both are best-effort. The local collector must not block redirects. |
| Lambda, S3, queue | Floci Lambda/S3/SQS if the required APIs and triggers work; otherwise an explicitly documented local adapter | S3 notifications/SQS/Lambda and S3 archive | Verify integration and retries; a local adapter is not proof of AWS trigger behavior. |
| Analytics | Same aggregation contract and PostgreSQL model; Floci S3 archive | Same application contract, RDS aggregates and S3 archive | Same semantic contract; delivery delay and completeness differ. |
| Authentication | Local development identity provider or clearly gated development identities | Verified OIDC identity provider and tenant membership | Production authentication and token validation must be tested separately. |
| IAM and monitoring | Floci IAM/CloudWatch stubs and structured local logs | AWS IAM, CloudWatch metrics, alarms and dashboards | Stubs do not enforce AWS policy or reproduce CloudWatch behavior. |
| DNS, TLS, failover | Local hostnames, optional self-signed TLS and simulated health failures | Route 53, ACM, CloudFront, regional origins and health checks | AWS-only behavior and real failover require deployment tests. |
| Terraform | Shared modules where APIs overlap; explicit local endpoint/provider configuration | AWS provider with real services | Unsupported resources are intentionally omitted/stubbed locally, not treated as validated. |

## Phase 0 assumptions and approval decisions

1. Single globally unique namespace, permanent code reservation, `302` default and opt-in `301`.
2. Best-effort edge logs give complete *coverage of cache paths*, not guaranteed complete or real-time accounting.
   Audit-grade billing and a strict freshness guarantee are out of scope without another ingestion architecture.
3. Cache invalidation and asynchronous replication cannot provide immediate revocation. Cached `301` responses may
   persist beyond any configured server TTL; use `302` for links requiring revocation.
4. Proposed aggregate store is PostgreSQL; AWS multi-region failover is a designed target requiring dedicated
   implementation and drills, not an automatic consequence of Route 53.
5. Authentication provider, retention periods, traffic/cost budget, geographic enrichment source and exact availability
   objectives require approval before their implementation phases.

Continue with [design](./02-design-document.md), [architecture](./03-architecture-diagrams.md),
[flows](./04-data-flow-diagrams.md), and [C4 diagrams](./05-c4-diagrams.md).
