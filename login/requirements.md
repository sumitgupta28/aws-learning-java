# Distributed User Registration & Login Service — Requirements Specification

## 1. Project Overview
Build an enterprise-grade, security-hardened **User Registration and Authentication Platform** designed to evolve systematically from a single-region MVP supporting ~100 users into a globally distributed, active-active hyperscale identity system capable of handling billions of accounts and high-concurrency traffic spikes.

### Core Technology Stack
- **Backend:** Java 21+, Spring Boot 3.4+, Spring Security, Spring Data JPA, Gradle (Groovy DSL `build.gradle`), Lombok
- **Database & Migrations:** PostgreSQL 16+, Flyway (`src/main/resources/db/migration/`)
- **Caching & Messaging (Phase 2+):** Redis (Spring Data Redis / Lettuce), Apache Kafka (Transactional Outbox pattern)
- **Frontend:** React 19+, TypeScript, Vite, Tailwind CSS, TanStack Query, React Hook Form + Zod
- **Infrastructure & Deployment:** Docker, Docker Compose, PgBouncer, GeoDNS / Edge API Gateway

---
## Phase wise implementation Guidelines
- Don't build features that are tightly coupled to a single region or monolithic architecture; always consider future sharding and multi-region deployment.
- Design APIs and data models with eventual consistency and idempotency in mind to facilitate smooth scaling across regions.
- Implement robust logging, monitoring, and alerting from the outset to ease future multi-region operations and debugging.
- Ensure security best practices are followed, including proper handling of secrets, encryption at rest and in transit, and regular security audits.
- Build 1 phase at a time, ensuring each phase is fully functional and tested before moving to the next only after meeting all defined objectives and quality criteria and confirmed by user acceptance.
- See `.github/copilot-instructions.md` for guidance on using Copilot effectively during development.
- Any deviations from the phased implementation guidelines must be documented and approved by the project lead.
- For any architectural or implementation decisions that deviate from the phased roadmap, provide a clear rationale and obtain approval from the project lead and document the decision for future reference along with other suggested options.
---

## 2. Phased Architecture & Scaling Roadmap

| Stage | Target Scale & Topology | Key Architectural Shifts |
| :--- | :--- | :--- |
| **Phase 1: MVP** | ~100 users, single region | Spring Boot monolith, PostgreSQL, Flyway migrations, stateful/JWT auth, React + Tailwind SPA. |
| **Phase 2: Multi-Region** | Multi-geo, low latency | Stateless JWT (RS256/JWKS), GeoDNS routing, PostgreSQL primary + regional read replicas, Redis token/session store. |
| **Phase 3: High Concurrency** | Millions of users, heavy spikes | Read/write splitting, connection pooling (PgBouncer), Redis rate limiting, Kafka async event pipelines, Argon2id tuning. |
| **Phase 4: Hyperscale (Meta-tier)** | Billions of accounts, global active-active | Hash-sharded user stores (Citus / custom consistent hashing), cell-based architecture, passkeys/WebAuthn, edge token verification. |

---

## 3. Detailed Phase Requirements

### Phase 1: MVP (~100 Users, Single Region)
- **Objective:** Establish a secure, clean monolithic foundation with shard-ready data modeling.
- **Functional Requirements:**
  - User registration with email and password validation.
  - User authentication issuing short-lived Access Tokens (15 min) and HTTP-only, `Secure`, `SameSite=Strict` Refresh Tokens.
  - Refresh token rotation with family-based reuse detection and explicit logout revocation.
  - Protected user profile endpoint (`/api/v1/users/me`).
  - React + Tailwind CSS SPA featuring Register, Login, and Protected Dashboard views with silent token refresh interceptors.
- **Data & Architecture Requirements:**
  - Use time-sortable UUIDv7 primary keys (`users`, `refresh_tokens`) from Day 1 for future sharding compatibility.
  - Include `region_code` metadata on user records to prepare for multi-geo expansion.
  - Manage all schema changes exclusively via Flyway migrations (`ddl-auto=validate`).
  - Package backend strictly across `controller`, `dto`, `service`, `repository`, `model`, `security`, and `exceptions`.

### Phase 2: Multi-Region (Multi-Geo, Low Latency)
- **Objective:** Serve users across multiple countries with low-latency token validation and regional data routing.
- **Functional & Architectural Requirements:**
  - **Asymmetric Token Signing:** Migrate from symmetric HMAC to asymmetric RS256/ES256 signing and expose a standard `/.well-known/jwks.json` endpoint for local verification by regional services.
  - **Geo-Routing & Read Replicas:** Route traffic via GeoDNS to the nearest regional deployment. Direct write operations to the primary PostgreSQL instance and read-only queries (`@Transactional(readOnly = true)`) to regional read replicas using Spring `AbstractRoutingDataSource`.
  - **Distributed Cache:** Deploy regional Redis clusters to cache user security state, JWKS keys, and sliding-window login attempt counters.

### Phase 3: High Concurrency (Millions of Users, Heavy Spikes)
- **Objective:** Prevent resource exhaustion during massive login/registration surges.
- **Functional & Architectural Requirements:**
  - **Connection Pooling:** Place PgBouncer (transaction pooling mode) in front of PostgreSQL instances to multiplex thousands of concurrent application connections.
  - **CPU Thread Isolation:** Tune Argon2id memory/iteration parameters and isolate password hashing/verification onto a dedicated, bounded Java `ExecutorService` so CPU-bound crypto operations never starve health checks or token refreshes.
  - **Distributed Rate Limiting:** Enforce sliding-window rate limits per IP, email, and subnet in Redis to mitigate credential stuffing and brute-force attacks.
  - **Asynchronous Event Pipelines:** Implement the PostgreSQL Transactional Outbox pattern publishing domain events (`UserRegistered`, `PasswordChanged`, `LoginFailed`) to Apache Kafka for async email delivery, audit logging, and fraud scoring.

### Phase 4: Hyperscale / Meta-Tier (Billions of Accounts, Global Active-Active)
- **Objective:** Achieve horizontal write scalability, fault isolation, and sub-50ms global authentication.
- **Functional & Architectural Requirements:**
  - **Horizontal Database Sharding:** Partition user and credential tables across independent PostgreSQL shards using consistent hashing (`MurmurHash3`) on `user_id` alongside an email-hash lookup directory (via Citus or application-level shard routing).
  - **Cell-Based Architecture:** Isolate infrastructure into self-contained deployment cells (each containing dedicated compute, Redis, and DB shards) to contain blast radius during regional or hardware failures.
  - **Passwordless & Edge Auth:** Support FIDO2 / WebAuthn Passkeys to eliminate server-side password hashing overhead and perform JWT signature verification directly at the CDN / API Gateway edge.

---

## 4. Non-Functional & Security Baseline (All Phases)
- **Account Enumeration Prevention:** Return uniform HTTP responses and consistent execution timing across valid and invalid email lookups during registration and login.
- **Error Handling:** Standardize all API errors using RFC 7807 `ProblemDetail` via `@RestControllerAdvice`.
- **Observability:** Instrument request latency, hashing queue depth, cache hit ratios, and replication lag via Micrometer, Prometheus, and OpenTelemetry.
