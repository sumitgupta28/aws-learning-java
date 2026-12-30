# Order Service

## Decision

| Problem | Alternative | Chosen approach |
|---|---|---|
| Enforce per-user order ownership | Trust client-supplied owner IDs | Derive owner from validated JWT `email`, falling back to `sub` |

```mermaid
flowchart LR
    Bff -->|"Okta bearer JWT"| Controller
    Controller --> Service
    Service --> Resolver["JWT owner resolver"]
    Service --> Repository
    Repository --> Store[("In-memory owner store")]
```

The service exposes `POST/GET /internal/orders` and rejects unauthenticated callers. The repository is deliberately
ephemeral for this learning milestone and must be replaced with durable storage before production.

Run from `backend-service/`:

```bash
export OKTA_ISSUER_URI='https://your-domain/oauth2/default'
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew :order-service:test :order-service:bootRun
```
