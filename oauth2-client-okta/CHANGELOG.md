# Changelog

## Unreleased

### Added

- Add Phase 0 requirements, design, architecture, data-flow, and C4 documentation.
- Add Java 21/Spring Boot 4.2.1 Gradle multi-project backend with Spotless.
- Add Okta confidential BFF, session/CSRF security, proactive access-token refresh, and one downstream retry.
- Add JWT-protected owner-isolated in-memory order service.
- Add React/Vite/Tailwind frontend with credentialed CSRF-aware API access.
- Add structured correlation logs, multi-stage Dockerfiles, Compose configuration, and local setup guidance.

### Fixed

- Use Spring Boot 4 Jackson 3 `JsonMapper` in security error handlers.
- Permit Spring Boot liveness/readiness actuator subpaths used by Docker health checks.
- Add optional OIDC API audience propagation and JWT audience validation for Auth0-compatible providers.
