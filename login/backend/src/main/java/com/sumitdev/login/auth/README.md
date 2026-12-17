# Authentication feature

## Phase 1

Coordinates Argon2id credential verification, short-lived access tokens, and persisted refresh-token families. Registration stores the normalized ISO 3166-1 alpha-2 `regionCode` selected by the client as home-country metadata. Login validates the selected country but authenticates only by password/email; travelers and movers may select a different country. JWTs include the current request country in the contextual `region` claim.

## Phase 2

Access tokens are signed with RS256 and carry a stable `kid`. The public `/.well-known/jwks.json` endpoint supports regional verification without distributing private key material. Redis provides failure-tolerant user security-state caching and sliding-window attempt counters; PostgreSQL remains authoritative for credentials and token-family mutations. The cache may be disabled with `noop` mode during isolated tests or outage drills.

Refresh requires a valid selected country in `X-Region-Code` and verifies the token owner before rotation, but never compares the country with registration metadata. Changing country cannot authorize or reject a token. A successful rotation locks the complete family, marks the prior token replaced, and persists exactly one replacement. Reuse of an inactive token revokes every family member.

```mermaid
flowchart LR
    Browser -->|credentials + region / cookie + X-Region-Code| AuthController
    AuthController --> AuthService
    AuthService --> UserRepository
    AuthService --> RefreshTokenRepository
    AuthService --> JwtService
    AuthService --> Redis[(Regional Redis)]
    AuthService --> Primary[(PostgreSQL primary)]
    RefreshTokenRepository --> Primary
    JwtService --> JWKS[Public JWKS]
```
