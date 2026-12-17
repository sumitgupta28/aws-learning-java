# Changelog

## 0.1.0

- Add the Phase 1 Spring Boot identity backend.
- Add PostgreSQL/Flyway persistence, Argon2id credentials, HMAC JWT access tokens, and rotating refresh-token families.
- Add authenticated profile, RFC 7807 errors, CORS, actuator metrics, and focused unit tests.
- Add client-selected ISO country registration, contextual login/refresh region validation, JWT region claims, and `X-Region-Code` CORS support without using country as an authentication credential.
- Add Phase 2 RS256/JWKS token infrastructure, primary/replica read-write routing, and Redis-backed hot state.
