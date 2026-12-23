# Login Service Architecture and Data Flows

This document describes the phase-by-phase architecture, component responsibilities, trust boundaries, and
end-to-end data flows for the distributed registration and authentication platform. The authoritative product and
acceptance requirements are in [requirements.md](./requirements.md).

## Current implementation status

| Phase | Status | Implemented topology |
|---|---|---|
| Phase 1 | Complete foundation, evolved into Phase 2 | React SPA, Spring Boot API, PostgreSQL, Flyway, Argon2id, rotating refresh-token families |
| Phase 2 | Implemented locally | RS256/JWKS, PostgreSQL primary plus streaming replica, Redis hot state, read/write transaction routing |
| Phase 3 | Design target | PgBouncer, bounded password-hashing executor, enforced distributed limits, Kafka transactional outbox |
| Phase 4 | Design target | User shards, global lookup directory, deployment cells, passkeys, edge token verification |

Phase 2 does not provide real geographic DNS. The local Compose environment simulates a regional replica and Redis
deployment. Phase 3 and Phase 4 components must be introduced only after the preceding phase's acceptance gate is
met.

## Architecture principles

1. Keep the browser-facing API stable while deployment topology changes behind it.
2. Treat PostgreSQL as authoritative for credentials and refresh-token state.
3. Keep access tokens short-lived and independently verifiable; never persist access-token plaintext.
4. Store only hashes of opaque refresh tokens and one-way password hashes.
5. Treat Redis and read replicas as derived or eventually consistent infrastructure. They must not authorize a
   request when stronger consistency is required.
6. Route all writes to the primary or owning shard and use read-only transactions for replica reads.
7. Use UUIDv7 identifiers, immutable `kid` values, and idempotency keys so records and events can be correlated
   across regions and migrations.
8. Make every phase independently deployable, observable, testable, and reversible.

## Logical components

| Component | Responsibility | Source of truth |
|---|---|---|
| React SPA | Registration, login, in-memory access-token storage, silent refresh, protected profile UI | No authentication state survives a page reload except refresh cookie and country preference |
| Auth controller/service | Registration, credential verification, token issuance, refresh rotation, logout | Coordinates PostgreSQL and cache operations |
| User service/repository | Read the authenticated user's profile | PostgreSQL |
| JWT service/JWKS endpoint | Sign and locally verify short-lived access tokens; publish public verification keys | Private signing material in secret storage; JWKS is derived public data |
| Refresh-token repository | Persist token families, hashes, replacement links, expiry, and revocation | PostgreSQL |
| Redis | Cache security state and JWKS; record login-attempt events in a sliding window | Derived, TTL-bound cache and counters |
| PostgreSQL primary | Authoritative identity and refresh-token writes | Durable system of record |
| PostgreSQL replica | Eventual-consistency read path for read-only transactions | Derived from primary WAL |
| GeoDNS / edge | Select a healthy regional deployment in Phase 2+ | Deployment configuration |
| Kafka/outbox (Phase 3+) | Publish committed identity events without dual-write races | PostgreSQL outbox is authoritative until publication |
| User shards/cells (Phase 4) | Horizontally scale authoritative user ownership | One owning shard per user |

## Trust and data boundaries

- Browser to API: untrusted input over TLS; validate every request and enforce credentialed CORS.
- Access token: a short-lived assertion carried in the `Authorization: Bearer` header and retained only in browser
  memory. In later phases, it is verifiable at an edge or regional verifier.
- Refresh token: a high-entropy opaque bearer secret carried only in an `HttpOnly`, `Secure`,
  `SameSite=Strict` cookie. Its SHA-256 digest is authoritative in PostgreSQL.
- API to PostgreSQL: authenticated, encrypted in production, and scoped by regional deployment.
- API to Redis: authenticated and encrypted in production. Cached values are disposable.
- API to Kafka: event publication occurs only after the corresponding database transaction commits.
- Signing private key: never exposed through JWKS or frontend responses; rotate by `kid`.

## Phase 1: secure single-region foundation

### Decision: problem / alternatives / chosen approach

- **Problem:** Establish a secure identity service without forcing the first implementation to use a permanent
  deployment topology.
- **Alternatives:** Server-managed sessions; long-lived tokens in browser storage; or deploying all future-scale
  infrastructure immediately.
- **Chosen approach:** A Spring Boot monolith with a single PostgreSQL writer, Flyway migrations, Argon2id password
  hashes, 15-minute access tokens, and opaque rotating refresh-token families. UUIDv7 keys and `region_code`
  metadata preserve room for later routing and sharding.

```mermaid
flowchart LR
    Browser[React SPA] -->|HTTPS REST| API[Spring Boot identity API]
    API -->|JPA and Flyway| DB[(PostgreSQL primary)]
    API --> Password[Argon2id password encoder]
    API --> Tokens[JWT and refresh-token service]
    Browser -->|HTTP-only refresh cookie| API
```

### Phase 1 responsibilities

| Concern | Flow |
|---|---|
| Registration | Validate and normalize input, hash the password, perform the duplicate-email check, insert `users` |
| Login | Normalize email, load user, verify Argon2id hash, create refresh-token row, issue access token |
| Protected read | Validate bearer token, extract subject, load profile from PostgreSQL |
| Refresh | Lock token family, verify active state, create replacement row, revoke/replace prior row |
| Logout | Lock and revoke every member of the presented token family, expire browser cookie |
| Schema evolution | Flyway migration first; Hibernate validates and never creates or mutates the schema |

### Phase 1 phase gate

- Registration, login, refresh, logout, and profile flows pass automated and end-to-end verification.
- Duplicate registration and invalid login do not reveal whether an email exists.
- Refresh-token plaintext is absent from logs and the database.
- Reusing a revoked refresh token revokes the complete family.
- Database schema is reproducible from an empty PostgreSQL database.
- Operational health and request metrics are exposed.

## Phase 2: regional delivery with centralized writes

### Decision: problem / alternatives / chosen approach

- **Problem:** Regional services and edge verifiers need low-latency token verification and read access without
  distributing a shared signing secret or introducing active-active identity writes prematurely.
- **Alternatives:** Continue HMAC signing; route every read to the primary; or add distributed write consensus before
  the user model and failure handling are ready.
- **Chosen approach:** RS256 signing with public JWKS, one PostgreSQL primary, regional streaming replicas for
  read-only transactions, GeoDNS/edge routing, and failure-tolerant regional Redis.

```mermaid
flowchart TB
    Client[React or API client] -->|TLS| DNS[GeoDNS or edge router]
    DNS --> API[Regional Spring Boot API]
    API -->|write transaction| Primary[(PostgreSQL primary)]
    Primary -->|asynchronous WAL replication| Replica[(Regional read replica)]
    API -->|read-only transaction| Replica
    API -->|security state, JWKS, attempt events| Redis[(Regional Redis)]
    API -->|private-key signing| KMS[Deployment secret or KMS]
    Verifier[Regional verifier or gateway] -->|public keys by kid| JWKS[/.well-known/jwks.json]
    JWKS --> Redis
```

### Phase 2 routing and consistency

| Operation | Database route | Cache behavior | Consistency |
|---|---|---|---|
| Register | Primary write | Populate security state after commit | Strong for the write; cache is best-effort |
| Login | Primary write transaction because a token row is inserted | Redis-first user state, PostgreSQL fallback; record attempt event | Strong for token creation |
| Refresh | Primary transaction | Cache is not authoritative | Serializable effect through locked family rows |
| Logout | Primary transaction | No cache dependency | Strong revocation in the authoritative database |
| Profile | Regional read replica | No security decision depends on cache | Eventually consistent with primary |
| JWT verification | No database call | JWKS may be cached in Redis | Valid until token expiry, subject to key availability |

A profile read immediately after a write can observe replication lag. Clients must not assume read-after-write
consistency across this boundary. Authentication mutations intentionally execute on the primary.

Redis failure is an availability optimization, not an authentication failure: security-state lookup falls back to
PostgreSQL and login-attempt recording is failure-tolerant. Phase 2 currently records attempt events; Phase 3 introduces
enforced throttling and rejection behavior.

### Phase 2 phase gate

- Private signing keys are supplied by deployment secret storage; only the matching public key appears in JWKS.
- `kid`-based key rotation is rehearsed without changing API contracts.
- Primary loss, replica lag, cache outage, and key lookup failure are covered by runbooks and failure tests.
- Replication lag is measured; profile reads do not fail over to an accidental write route.
- Regional deployments use local Redis and replica endpoints selected by configuration.

## Phase 3: concurrency isolation and asynchronous processing

### Decision: problem / alternatives / chosen approach

- **Problem:** Login and registration spikes can exhaust PostgreSQL connections and CPU before cryptographic
  processing reaches its intended throughput.
- **Alternatives:** Increase only application and database instance sizes; perform Argon2id work on request threads; or
  publish events directly to Kafka inside the API transaction.
- **Chosen approach:** Add PgBouncer for connection multiplexing, isolate Argon2id work in a bounded executor,
  enforce Redis-backed distributed limits, and publish committed domain events through PostgreSQL's transactional
  outbox.

```mermaid
flowchart TB
    Edge[GeoDNS / edge gateway] --> Rate[Regional API and rate-limit policy]
    Rate --> Auth[Spring Boot auth service]
    Auth --> Queue[Bounded Argon2id executor]
    Queue --> Auth
    Auth --> Redis[(Regional Redis)]
    Auth --> Bouncer[PgBouncer transaction pool]
    Bouncer --> Primary[(PostgreSQL primary)]
    Primary --> Replica[(Regional replicas)]
    Auth -->|user write + outbox event in one transaction| Primary
    Publisher[Outbox relay] -->|published but uncommitted state| Outbox[(Outbox table)]
    Publisher --> Kafka[Apache Kafka]
    Kafka --> Email[Email worker]
    Kafka --> Audit[Audit worker]
    Kafka --> Fraud[Fraud scoring]
```

### Phase 3 controls

| Pressure point | Control |
|---|---|
| Connection spikes | PgBouncer transaction pooling with application-side bounded pools |
| CPU contention | Bounded Argon2id executor; do not block health checks or refresh threads indefinitely |
| Credential stuffing | Sliding-window limits per IP, normalized-email hash, and subnet in Redis |
| Rate-limit Redis failure | Follow a documented fail-open or fail-closed policy per endpoint; Phase 3 must choose and test it |
| Event delivery | Insert outbox row in the same PostgreSQL transaction as the user/token change; publish after commit |
| Duplicate event handling | Include event ID and aggregate ID; consumers use idempotent inbox/processed-event state |
| Backpressure | Bound queues, define timeouts, reject excess work with retry guidance, and expose queue depth |

### Phase 3 phase gate

- PgBouncer transaction-pooling mode is load-tested with the JPA transaction lifecycle.
- Argon2id queue saturation returns controlled failures rather than exhausting request threads.
- Redis rate limits are tested across multiple API instances and expiration boundaries.
- A crash between database commit and Kafka delivery does not lose an event.
- Duplicate Kafka delivery is safe for all consumers.
- Load tests prove target concurrency, bounded p95 latency, and recovery behavior.

## Phase 4: hyperscale active-active cells

### Decision: problem / alternatives / chosen approach

- **Problem:** A single authoritative writer and globally shared identity topology cannot provide unlimited write
  scale or contain every regional failure.
- **Alternatives:** Vertically scale the primary, asynchronously replicate independent writable primaries, or move all
  identity state to one global consensus database.
- **Chosen approach:** Route each user to one immutable owner shard within a self-contained cell, use a separate
  email-hash lookup directory, keep the token contract stable, and move public-key verification to the edge. Add
  WebAuthn as a passwordless credential while retaining migration and account-recovery controls.

```mermaid
flowchart TB
    Client[Global client] --> Edge[CDN / API gateway]
    Edge -->|verify access JWT with JWKS| CellA[Deployment cell A]
    Edge --> CellB[Deployment cell B]
    Directory[Email-hash lookup directory] --> Router[Identity shard router]
    CellA --> Router
    CellB --> Router
    Router -->|consistent hash user_id| A[(Cell A PostgreSQL shard)]
    Router -->|consistent hash user_id| B[(Cell B PostgreSQL shard)]
    CellA --> RedisA[(Regional Redis)]
    CellB --> RedisB[(Regional Redis)]
    A --> BusA[Cell event bus]
    B --> BusB[Cell event bus]
    BusA --> Global[Cross-cell event stream / audit]
    BusB --> Global
```

### Phase 4 ownership model

- `user_id` selects the owning user shard. The owner does not change during ordinary traffic or regional routing.
- Registration resolves email ownership/uniqueness through the email-hash lookup directory before user creation.
- Refresh-token rows are co-located with the user and credential records.
- Every cross-shard change must use an idempotent workflow, compensating action, or reconciliation process; no
  application transaction spans independent shards.
- Each cell has dedicated compute, cache, database capacity, monitoring, and failure isolation.
- A cell outage affects only the users owned by that cell unless a pre-provisioned failover or re-ownership procedure
  is invoked.
- Edge verification reduces protected-request latency but cannot replace authoritative refresh-token revocation,
  password checks, or account recovery.

### Phase 4 phase gate

- Deterministic shard routing is tested across every supported user ID.
- Registration cannot create duplicate normalized email identities under concurrent cross-region attempts.
- User relocation/re-sharding has an online, restartable procedure and a reconciliation check.
- A failed cell has a documented blast radius, recovery objective, and tested recovery/failback procedure.
- WebAuthn ceremonies, credential revocation, recovery, and device loss are independently tested.
- Global JWT key rotation reaches all edges before old-key removal.

## End-to-end data flows

### Registration

```mermaid
sequenceDiagram
    autonumber
    participant B as Browser
    participant A as Auth API
    participant C as Password encoder
    participant P as PostgreSQL primary
    participant R as Regional Redis

    B->>A: POST /api/v1/auth/register
    A->>A: Validate and normalize email and region code
    A->>C: Hash password with Argon2id
    A->>P: Check whether normalized email exists
    alt Email is new
        A->>P: Insert user with UUIDv7 and region metadata
        P-->>A: Commit
        A->>R: Populate security-state cache after commit
    else Email already exists
        A-->>A: Return through the uniform acknowledgement path
    end
    A-->>B: 201 registration acknowledgement
```

The password is hashed before the duplicate-email branch so duplicate and non-duplicate requests follow comparable
work. The API returns the same response in both cases.

### Login

```mermaid
sequenceDiagram
    autonumber
    participant B as Browser
    participant A as Auth service
    participant R as Regional Redis
    participant P as PostgreSQL primary
    participant J as JWT signer

    B->>A: POST /api/v1/auth/login
    A->>R: Record attempt and look up security state
    alt Cache hit
        R-->>A: User security state
    else Cache miss or failure
        A->>P: Load normalized email
        P-->>A: User or no row
        A->>R: Best-effort cache fill
    end
    A->>A: Verify password or execute equivalent dummy-hash work
    alt Invalid credentials
        A-->>B: Uniform 401 problem response
    else Valid credentials
        A->>P: Insert first refresh-token generation with token hash
        A->>J: Sign 15-minute access token with kid and context region
        P-->>A: Commit
        A-->>B: JSON access token plus HTTP-only refresh cookie
    end
```

Phase 3 inserts an enforced rate-limit decision before password verification. Phase 4 may route the write to the
selected user's shard but keeps the response contract unchanged.

### Protected profile request

```mermaid
sequenceDiagram
    autonumber
    participant B as Browser
    participant F as JWT filter
    participant U as User service
    participant P as Regional PostgreSQL replica

    B->>F: GET /api/v1/users/me with Bearer token
    F->>F: Verify signature, issuer, expiry, token type, and required claims
    F->>U: Authenticate with token subject
    U->>P: Read-only profile query
    P-->>U: User projection
    U-->>B: UserProfileResponse DTO
```

The API never exposes the `User` entity in a controller signature. Later edge verification can stop an invalid token
before it reaches the application, but the application retains verification as defense in depth.

### Silent access-token refresh

```mermaid
sequenceDiagram
    autonumber
    participant B as React API client
    participant A as Auth API
    participant P as PostgreSQL primary
    participant J as JWT signer

    B->>A: POST /api/v1/auth/refresh with cookie and X-Region-Code
    A->>P: Hash token and lock all rows in its family
    alt Token is active and unexpired
        A->>P: Insert replacement and revoke/replace presented generation
        A->>J: Issue replacement access token
        P-->>A: Commit
        A-->>B: Access token plus rotated secure cookie
        B->>B: Retry the originally failed protected request once
    else Token reused, expired, or revoked
        A->>P: Revoke complete token family
        A-->>B: 401 problem response
        B->>B: Clear in-memory access token and return to sign-in
    end
```

Rotation and revocation occur in the same authoritative transaction. Changing the request country changes only the
new access token's contextual `region` claim; it does not invalidate the token family or alter the stored home
country.

### Logout

```mermaid
sequenceDiagram
    participant B as Browser
    participant A as Auth API
    participant P as PostgreSQL primary

    B->>A: POST /api/v1/auth/logout with refresh cookie
    alt Known token
        A->>P: Lock and revoke the complete family
        P-->>A: Commit
    else Missing or unknown token
        A->>A: Treat as already logged out
    end
    A-->>B: 204 and expired refresh cookie
    B->>B: Clear in-memory access token
```

Existing access tokens remain cryptographically valid until their short expiry; logout prevents obtaining a
replacement token through that refresh family. If immediate global bearer revocation becomes mandatory, the system
needs a separate version/revocation check and an explicitly documented availability/consistency trade-off.

### Committed domain event (Phase 3+)

```mermaid
sequenceDiagram
    autonumber
    participant A as Auth service
    participant P as PostgreSQL primary
    participant O as Outbox relay
    participant K as Kafka
    participant W as Consumer

    A->>P: Begin transaction
    A->>P: Write domain state
    A->>P: Insert idempotent outbox event
    A->>P: Commit
    O->>P: Read unpublished events
    O->>K: Publish event keyed by aggregate and event ID
    K-->>O: Acknowledgement
    O->>P: Mark event published
    K->>W: Deliver event, possibly more than once
    W->>W: Deduplicate by event ID
```

The event relay must not publish an event for an uncommitted transaction and must tolerate duplicate publication.

## Data model and ownership

| Record | Identifier | Owner | Mutation rule |
|---|---|---|---|
| User | UUIDv7 `users.id` | PostgreSQL primary in Phase 1–3; user shard in Phase 4 | Write only through auth/user services |
| Refresh-token generation | UUIDv7 `refresh_tokens.id` | User's database owner | Insert on issue; mutate replacement/revocation metadata only |
| Refresh-token family | UUIDv7 `family_id` | Same owner as the user | Lock and mutate all members atomically for reuse/logout revocation |
| Security-state cache | Hashed email key | Regional Redis | Derived, TTL-bound; never a durable credential record |
| Login attempt | Hashed principal/IP-derived key | Regional Redis | Sliding-window counter; Phase 3 enforcement policy required |
| Domain event | UUID/UUIDv7 event ID | PostgreSQL outbox, then Kafka consumers | At-least-once delivery with idempotent consumption |
| JWKS key | Stable `kid` | Signing key deployment | Publish only public material; overlap old and new keys during rotation |

The physical Phase 1–2 tables are documented in the project [README](./README.md). Their UUIDv7 columns are retained
when the system moves to Phase 4. `region_code` remains country/routing metadata; it is not an authorization credential
and must not prevent a user from traveling or moving.

## Cross-cutting observability and operations

The following signals are required across all phases:

| Category | Required measurements |
|---|---|
| API | Request count and latency by operation/status, without raw email or token values |
| Authentication | Registration/login/refresh/logout outcome counts, Argon2id duration, token-family reuse |
| Capacity | Request concurrency, hashing queue depth, executor rejection count, database pool saturation |
| Data stores | PostgreSQL connection count, lock duration, transaction latency, replica lag |
| Cache | Hit/miss ratio, command latency, failure count, login-attempt cardinality |
| Messaging (Phase 3+) | Outbox backlog age, relay lag, Kafka delivery failures, consumer lag, duplicate suppression |
| Sharding (Phase 4) | Per-shard request/error rate, shard skew, directory hit/miss, rebalancing progress, cell health |
| Security | Key age/rotation, JWKS failures, rate-limit decisions, suspicious attempt bursts |

Logs, metrics, and traces must use a correlation ID plus safe identifiers such as user ID or event ID. Raw passwords,
refresh-token values, JWT strings, private keys, and raw email addresses must not be logged.

## Failure behavior

| Failure | Current or target behavior |
|---|---|
| Redis unavailable | Phase 2 falls back to PostgreSQL for state; attempt recording and cache fill are best-effort |
| Read replica unavailable or too stale | Profile read fails or follows an operator-defined read policy; never silently switch the transaction to a writer |
| Primary unavailable | Authentication mutations fail with a controlled response; replicas remain read-only |
| Signing key unavailable | Token issuance fails; existing access tokens remain verifiable while the public key is available |
| JWKS unavailable at verifier | Verifier uses its last valid cached key until expiry/refresh policy; never accepts an unverified token |
| Outbox relay unavailable (Phase 3+) | Events accumulate durably in PostgreSQL and publish after recovery |
| Kafka unavailable (Phase 3+) | Relay retries with backoff and marks no successful publication |
| User shard unavailable (Phase 4) | Isolate impact to that shard/cell; route unaffected shards normally |

## Migration roadmap

1. Finish and record Phase 1 acceptance evidence.
2. Enable RS256/JWKS and complete key-rotation rehearsal.
3. Add read/write routing and validate replica-lag behavior.
4. Add Redis as a fail-safe optimization, then test cache outage.
5. Introduce PgBouncer and bounded password-hashing execution.
6. Add enforced distributed rate limits with documented failure behavior.
7. Add the outbox table and relay before enabling asynchronous consumers.
8. Establish global email-lookup uniqueness semantics before user sharding.
9. Deploy self-contained cells, shard the refresh/user state, and rehearse shard recovery.
10. Add edge JWT verification and WebAuthn without changing the existing browser API abruptly.

Each step must have backward-compatible database migrations, a rollback or disable switch, dashboards, alerts, and an
acceptance record before the next step begins.
