# AWS Learning Java

A collection of independent, runnable Java and Spring Boot learning projects covering AWS services, distributed
systems, databases, messaging, caching, API design, and real-time communication. Each project owns its build,
documentation, infrastructure, and startup instructions; the repository does not have a root build.

## Projects

| Project | Focus | Technologies |
|---|---|---|
| [File Upload Demo](./file-upload-demo/README.md) | Multipart, chunked, and presigned-URL uploads to S3 | Spring Boot, React, AWS S3, Floci |
| [Transactional Outbox: Polling](./outbox-pattern-table/README.md) | Reliable DynamoDB-to-SQS delivery using a transactional outbox relay | Spring Boot, DynamoDB, SQS, Terraform, Floci |
| [Transactional Outbox: CDC](./outbox-pattern-cdc/README.md) | Outbox behavior using DynamoDB Streams and EventBridge Pipes | Spring Boot, DynamoDB Streams, EventBridge Pipes, SQS, Floci |
| [SQS & SNS Registration](./aws-sqs-sns/README.md) | Fan-out an asynchronous user-registration workflow with retry and DLQ handling | Spring Boot, PostgreSQL, SQS, SNS, Docker, Terraform |
| [REST + gRPC Communication](./rest-grpc-communication/README.md) | Browser REST boundary with typed internal gRPC communication, deadlines, and retries | Spring Boot, gRPC, protobuf, PostgreSQL, Kubernetes |
| [Redis Sentinel](./spring-redis-sentinel/README.md) | Redis CRUD, caching, data structures, replication, and automatic failover | Spring Boot, Redis Sentinel, PostgreSQL, Docker |
| [Temporal Saga](./spring-temporal/README.md) | Durable trip-booking workflow with compensation, retries, and signals | Spring Boot, Temporal, PostgreSQL |
| [Gateway Rate Limiter](./spring-cloud-gateway-rate-limiter/README.md) | Distributed request throttling at an API gateway with Redis | Spring Cloud Gateway, Reactive Redis, Helm |
| [AWS CDN Demo](./aws-cdn-demo/README.md) | Direct S3 image upload and CDN-style delivery behind presigned URLs | Spring Boot, React, S3, CloudFront pattern, Floci |
| [GeoPulse Dispatch](./geopulse-dispatch/README.md) | Explore spatial, temporal, and vector indexes with real query plans | Spring Boot, PostgreSQL, PostGIS, pgvector, React |
| [WebSocket Order Tracking](./spring-boot-websocket/README.md) | Push live order and delivery updates to a browser | Spring Boot, STOMP, SockJS, React |
| [Bloom & Cuckoo Filters](./data-filter-bloom-cuckoo/README.md) | Compare a rebuildable Bloom fraud screen with a deletable Cuckoo seat-hold filter | Spring Boot, Redis, React |
| [Consistent Hashing](./database-consistent-hashing/README.md) | Route and migrate user profiles across PostgreSQL shards | Spring Boot, PostgreSQL, Redis, React |
| [E-commerce Search](./e-commerce-search/README.md) | Build relevance-ranked product search with dynamic filters and database indexes | Spring Boot, PostgreSQL full-text search, React |
| [Event-Driven Document Processing](./event-driven-document-processing/README.md) | Upload directly to S3 and process images or PDFs asynchronously | Spring Boot, Lambda, S3, DynamoDB, SQS, React, Terraform |
| [Distributed Login](./login/README.md) | Secure registration, login, refresh-token rotation, and a multi-region roadmap | Spring Boot, PostgreSQL, JWT, Argon2id, React |
| [MongoDB Index Lab](./mongodb-index/README.md) | Experiment with unique, geospatial, compound, multikey, and TTL indexes | Spring Boot, Spring Data MongoDB, React |
| [Pagination Workbench](./search-pagination-type/README.md) | Compare offset, page, cursor, keyset, and time-based pagination over REST and GraphQL | Spring Boot, PostgreSQL, GraphQL, React |
| [High-Availability E-Commerce](./high-availability-e-commerce/README.md) | Build an idempotent order API with Floci, RDS PostgreSQL, DynamoDB, and a hybrid VPC design | Spring Boot, Floci, Terraform, ECS, RDS, DynamoDB |
| [Event-Sourced Payment Service](./event-sourced-payment-service/README.md) | Explore immutable payment events, transactional outbox delivery, CQRS replay, and aggregate time travel | Spring Boot, PostgreSQL, React, JdbcTemplate, Flyway |
| [CQRS Payment Service](./cqrs-payments-service/README.md) | Separate payment commands from projected reads with optimistic concurrency, transactional outbox delivery, retry handling, and keyset pagination | Spring Boot 3, PostgreSQL, React, Tailwind, JdbcTemplate, Flyway |

Additional background reading: [Top 10 AWS services and project blueprints](./aws-top-10-services-and-projects.md).

## Repository map

```mermaid
flowchart TD
    ROOT[AWS Learning Java]
    ROOT --> AWS[AWS and messaging]
    ROOT --> DIST[Distributed systems]
    ROOT --> DATA[Data and indexing]
    ROOT --> API[APIs and real time]

    AWS --> S3[S3 uploads and CDN]
    AWS --> OUTBOX[Transactional outbox and CDC]
    AWS --> EVENTS[SQS, SNS, Lambda and event processing]
    DIST --> CACHE[Redis Sentinel and rate limiting]
    DIST --> SAGA[Temporal Saga]
    DIST --> RPC[REST and gRPC]
    DIST --> SHARD[Consistent hashing and multi-region login]
    DIST --> CQRS[CQRS payment commands and projections]
    DATA --> SEARCH[PostgreSQL, MongoDB and pagination]
    DATA --> GEO[PostGIS and pgvector]
    DATA --> FILTERS[Bloom and Cuckoo filters]
    API --> WS[WebSocket]
    API --> FRONT[React frontends and REST/GraphQL APIs]
```

## Decision: problem / alternatives / chosen approach

- **Problem:** Learning cloud and distributed-system patterns through isolated snippets hides integration, deployment,
  failure, and observability concerns.
- **Alternatives:** A single monolithic sample application, provider-managed-only tutorials, or unrelated standalone
  snippets.
- **Chosen approach:** Keep each topic in an independent demo with its own README, infrastructure, application, tests,
  and reset workflow. Related AWS demos use Floci for local emulation where supported, while non-AWS demos use their
  own local dependencies.

## Prerequisites

Requirements differ by project. Common tools include:

- Java 21
- Docker and Docker Compose
- Node.js for demos with a React frontend
- Gradle wrapper included in each backend
- Terraform for projects that provision infrastructure
- AWS CLI for inspecting or provisioning local Floci resources

Check the linked project README before starting it.

## Run a project

Every demo is independent. Run commands from the selected project or its documented backend directory:

```bash
cd <project>
# Follow the project README for infrastructure and service startup.
```

Typical backend and frontend commands are:

```bash
./gradlew bootRun
./gradlew test
npm install
npm run dev
npm run build
```

Do not assume ports, environment variables, or build layout are shared. Use the module README as the source of truth.

### Common module working directories

Some demos do not run Gradle from the repository root. Use the documented subdirectory:

| Project | Working directory | Local ports |
|---|---|---|
| `file-upload-demo` | `file-upload-demo/file-upload-demo/` | Backend `8080`, UI `5173` |
| `outbox-pattern-table` | `outbox-pattern-table/order-service/` | Backend `8090`, UI `5174` |
| `outbox-pattern-cdc` | `outbox-pattern-cdc/order-service-cdc/` | Backend `8091`, UI `5175` |
| `aws-sqs-sns` | `aws-sqs-sns/` multi-project Gradle root | Services `8092`/`8093`, UI `5176` |
| `rest-grpc-communication` | `rest-grpc-communication/` multi-project Gradle root | REST `8094`, payment gRPC `9090`, UI `5177` |
| `geopulse-dispatch` | `geopulse-dispatch/geopulse-dispatch-backend/` | Backend `8098`, UI `5175` |
| `cqrs-payments-service` | `cqrs-payments-service/cqrs-payments-service-backend/` | Backend `8080`, UI `5181`, PostgreSQL `5434` |

Frontend projects use `npm run build` as the strict TypeScript check and `npm test` for Vitest suites. Integration
tests that use Testcontainers require a running Docker daemon.

## Local AWS with Floci

AWS learning projects commonly use [Floci](https://github.com/floci-io/floci) at `http://localhost:4566`:

```bash
docker run -d --name floci -p 4566:4566 floci/floci:latest
export AWS_ACCESS_KEY_ID=test
export AWS_SECRET_ACCESS_KEY=test
export AWS_REGION=us-east-1
```

Floci state is in-memory unless the project uses a configured persistence mechanism. Restarting it can invalidate
local Terraform state or require reprovisioning. `aws-sqs-sns` starts its own Floci on port 4566, so stop any shared
instance first. Project-specific reset and collision behavior is documented in each README.

Repository-specific Floci notes:

- `outbox-pattern-table`: after restarting in-memory Floci, remove stale local Terraform state before applying:
  `rm -f terraform.tfstate terraform.tfstate.backup && terraform apply` from its Terraform directory.
- `outbox-pattern-cdc`: initialize Terraform with
  `terraform init -backend-config=../backend-config/local.s3.tfbackend`; its state is stored in Floci S3.
- `outbox-pattern-cdc` Jenkins/EKS flows use the Floci network and reset scripts under
  [`outbox-pattern-cdc/ci`](./outbox-pattern-cdc/ci/). They share state with the demo's Floci-specific ECR and
  Terraform setup.

## Development notes

- There is no root Gradle or npm build.
- Keep new demos as independent top-level projects with their own README and resource naming.
- Avoid port collisions and shared AWS resource-name collisions between demos.
- Use the existing Gradle wrapper in the selected module.
