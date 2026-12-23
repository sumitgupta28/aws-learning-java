# Changelog

## Unreleased

### Frontend

- Added a React + TypeScript + Tailwind frontend on port `5181`.
- Added `/transactions` for authorize, capture, refund, and cancel commands.
- Added `/payments` for direct payment lookup and merchant keyset pagination.
- Added loading, empty, error, accepted-command, and eventual-consistency states.
- Added Vite route-rendering tests.

### Phase 4

- Added PostgreSQL Testcontainers integration infrastructure.
- Added command idempotency and transaction rollback integration tests.
- Added outbox relay, dead-letter, duplicate, and out-of-order projection integration tests.
- Added read-model keyset pagination integration coverage.
- Added ArchUnit tests for command/query separation and controller/repository layering.

### Phase 3

- Added concurrent-safe outbox claiming with `FOR UPDATE SKIP LOCKED`.
- Added savepoint-isolated projection/acknowledgment, exponential retry, and dead-letter handling.
- Added idempotent, version-guarded `read_model.payment_summary_view` projection.
- Added projected payment lookup and merchant keyset pagination with HMAC-signed cursors.
- Added pending, dead-letter, and lag Micrometer gauges.
- Added relay and cursor unit tests.

### Phase 2

- Added immutable payment lifecycle domain and monetary/state invariants.
- Added idempotent authorization, capture, refund, and cancellation command APIs.
- Added optimistic payment updates and transactional outbox insertion.
- Added RFC 7807 global exception handling for validation, conflicts, domain violations, and persistence failures.
- Added structured JSON logging and command-side domain/service tests.

### Phase 1

- Added the Java 21/Spring Boot 3 Gradle project scaffold.
- Added PostgreSQL Docker Compose configuration.
- Added write-model, outbox, and read-model Flyway migrations.
