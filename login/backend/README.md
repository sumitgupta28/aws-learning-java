# Login Backend

Java 21 / Spring Boot 3.5 identity service. Phase 1 established PostgreSQL/Flyway, Argon2id credentials, rotating refresh-token families, and the browser-facing API. Phase 2 adds RS256/JWKS signing, primary/replica transaction routing, and regional Redis-backed hot state. The service listens on port `8099` and permits credentialed browser requests from `http://localhost:5179`.

## Run

```bash
docker compose up -d
./gradlew bootRun
```

Set stable `JWT_PRIVATE_KEY`/`JWT_PUBLIC_KEY`, `JWT_KEY_ID`, primary/replica database URLs, credentials, and Redis settings for non-local environments. The `/.well-known/jwks.json` endpoint exposes only public RS256 verification material. Registration and login accept a client-selected `regionCode` containing an ISO 3166-1 alpha-2 country code. Input is trimmed and normalized to uppercase; registration persists the selected value as the user's home country in `users.region_code`. Country is a routing/context hint, not an authentication credential: a traveler can log in with any valid selected country. Issued JWTs contain the current request country in the `region` claim and the configured key identifier in the `kid` header.

Refresh requests must send the selected country in the required `X-Region-Code` header. The server validates the context but never compares it with the token owner's stored country; changing country does not affect refresh-token authorization or rotation. CORS allows this header for the configured frontend.

The refresh cookie is `HttpOnly`, `Secure`, `SameSite=Strict`; use a TLS-capable local origin or call the API over a client that supports secure localhost cookies.

Phase 2 Compose starts a PostgreSQL primary on `5432`, an asynchronously streamed replica on `5433`, and Redis on `6379`. Spring routes `@Transactional(readOnly = true)` work to the replica and every write transaction to the primary. Redis caches short-lived user security state and JWKS data and maintains sliding-window login-attempt counters; cache failures do not fail authentication. GeoDNS remains an external edge/operator concern and selects among independent regional deployments configured with local database and Redis endpoints.

## Verify

```bash
./gradlew test
./gradlew bootJar
```

The tests use an embedded H2 database in PostgreSQL-compatible mode and do not require Docker. The application itself requires PostgreSQL.
