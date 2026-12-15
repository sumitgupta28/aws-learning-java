# Changelog

## Unreleased

- Made fintech startup block-list entries configurable in `application.yml`.
- Store fintech Bloom membership and the exact block list in Redis via Redisson.
- Store ticket holds in Redisson `RCuckooFilter` and shared Redis seat state.
- Add read-only `GET /api/fintech/redis` and `GET /api/tickets/redis` endpoints and a third "Redis data" column on both pages.

## 0.0.1

- Added a standalone Spring Boot backend for Bloom-filter fintech screening.
- Added a Cuckoo-filter ticketing flow for twenty seats with 30-second hold expiration.
- Added RFC 7807 error responses, OpenAPI metadata, CORS, actuator health, tests, and Gradle wrapper.
