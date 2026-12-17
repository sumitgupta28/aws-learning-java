# User feature

## Phase 1

Exposes only DTO-based profile data and never allows a controller to depend directly on the repository. Registration persists the user's canonical ISO 3166-1 alpha-2 country in `region_code`; the protected `/api/v1/users/me` endpoint resolves the UUID subject established by access-token verification and returns that stored region.

```mermaid
flowchart LR
    AuthenticatedClient --> UserController
    UserController --> UserService
    UserService --> UserRepository
    UserRepository --> Replica[(PostgreSQL replica)]
```

## Phase 2

The read-only profile service is transaction-marked, so the routing data source reads from the configured regional PostgreSQL replica. Registration and other writes continue through the primary; replica propagation is asynchronous and eventually consistent.
