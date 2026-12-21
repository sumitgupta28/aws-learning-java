# Changelog

## Unreleased

- Replace fintech's in-memory Bloom filter and block list with Redis-backed Redisson structures and add Docker Compose.
- Replace the ticketing Cuckoo filter and local seat state with Redisson and Redis; upgrade Compose to Redis 8.2.
- Add read-only `GET /api/fintech/redis` and `GET /api/tickets/redis` endpoints and a third "Redis data" column on both pages.
- Add Bloom-filter deletion by rebuilding from authoritative Redis state, including durable seed tombstones and
  sanctions-list remove controls.
- Rename the fintech card field to card number, add editable Visa/Mastercard test-number suggestions, and validate PANs
  with the Luhn algorithm.

## 2026-12-14

- Add Spring Boot Guava Bloom Filter fraud and compliance screening APIs.
- Add CuckooFilter4J ticket hold, release, confirmation, and scheduled expiry workflow.
- Add React/Tailwind routes for fintech and interactive ticketing demonstrations.
- Add RFC 7807 errors, OpenAPI metadata, focused tests, and reference-style documentation.
