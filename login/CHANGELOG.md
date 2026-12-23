# Changelog

All notable changes to the login service are documented in this file.

## Unreleased

### Added

- Phase 1 Spring Boot identity backend on port 8099
- PostgreSQL 16 and Flyway-managed UUIDv7 identity schema
- Registration and login with Argon2id password hashing
- Short-lived HMAC JWT access tokens and rotating HTTP-only refresh-token families
- Refresh-token reuse detection and explicit logout revocation
- Protected user profile endpoint and RFC 7807 API errors
- React 19 authentication SPA on port 5179 with silent refresh
- Backend and frontend automated tests and local-development documentation
- Phase 2 RS256 signing and JWKS publication for independently verifiable access tokens
- Phase 2 PostgreSQL streaming replica routing for read-only transactions
- Phase 2 regional Redis security-state, JWKS, and login-attempt counter infrastructure
- Phase-separated architecture, decision, and Mermaid diagram documentation
- Phase-wise architecture and end-to-end data-flow reference covering Phases 1–4
