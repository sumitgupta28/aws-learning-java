# Changelog

## Unreleased

### Added

- Phase 1: PostgreSQL 16 Compose service, Flyway V1-V4 schema, sealed payment events, aggregate rehydration,
  optimistic-concurrency constraints, and invariant tests.
- Phase 2: JdbcTemplate event store, transactional outbox writes, durable initiation idempotency, command endpoints,
  RFC 7807 errors, and PostgreSQL integration tests.
- Phase 3: `FOR UPDATE SKIP LOCKED` relay, simulated downstream failures, exponential retry, CQRS checkpoints,
  idempotent projection updates, replay, query endpoints, and time travel.
- Phase 4: React/Vite/Tailwind dashboard for commands, event JSON, outbox monitoring, projection controls, ledger,
  and historical aggregate reconstruction.
- Phase 5: deterministic sample data, backend/frontend Docker images, full Compose startup, verification commands,
  and architecture/deployment documentation.

