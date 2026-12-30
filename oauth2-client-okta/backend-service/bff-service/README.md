# BFF Service

## Decision

| Problem | Alternative | Chosen approach |
|---|---|---|
| Browser-safe Okta token custody | Store bearer/refresh tokens in browser JavaScript | Keep authorized clients in the BFF session and expose a cookie-only API |

```mermaid
flowchart LR
    Browser -->|"session + CSRF"| Controller
    Controller --> Service
    Service --> Token["Okta token manager"]
    Service --> RestClient
    RestClient -->|"bearer JWT"| Orders
```

The service owns `GET /api/user`, `GET/POST /api/orders`, and `POST /api/logout`. It permits only
`http://localhost:5173` by default, refreshes with a 60-second skew, and retries one downstream `401`.

Run from `backend-service/`:

```bash
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew :bff-service:test :bff-service:bootRun
```

Required environment variables: `OKTA_ISSUER_URI`, `OKTA_CLIENT_ID`, and `OKTA_CLIENT_SECRET`. Use
`SESSION_COOKIE_SECURE=false` only for local plain-HTTP testing.
