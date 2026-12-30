# Architecture Diagrams

## Local Docker Architecture

The local stack uses real Okta for OIDC and local Docker networking for all application components. The order store is
part of the order-service process and resets when that container restarts.

```mermaid
flowchart LR
    Browser["Browser<br/>React application :5173"]

    subgraph Local["Docker Compose local environment"]
        Frontend["frontend<br/>Vite + React + Tailwind<br/>:5173"]
        Bff["bff-service<br/>Spring Boot OAuth2 client<br/>:8080"]
        Orders["order-service<br/>Spring Boot resource server<br/>:8081"]
        Session[("Servlet session<br/>OAuth2 authorized clients")]
        Store[("In-memory order store<br/>owner-keyed")]

        Frontend -->|"serve SPA"| Browser
        Browser -->|"CORS + session cookie"| Bff
        Bff -->|"session state"| Session
        Bff -->|"internal REST + bearer JWT"| Orders
        Orders -->|"create/list"| Store
    end

    Okta[("Okta Developer Tenant<br/>OIDC + OIDC discovery/JWKS")]
    Browser -->|"Authorization Code login"| Okta
    Bff -->|"code/token/refresh"| Okta
    Orders -->|"discover/validate issuer"| Okta
```

## Production-Oriented Architecture

This diagram shows the target deployment boundaries, not resources included in the initial Docker Compose stack.
Cloud ingress, a shared session store, and durable order persistence remain implementation/deployment work.

```mermaid
flowchart TB
    User["End user"]

    subgraph Edge["TLS edge / public zone"]
        Frontend["React static frontend<br/>HTTPS"]
        Gateway["Ingress / reverse proxy<br/>TLS termination"]
    end

    subgraph Private["Private application zone"]
        Bff["BFF replicas<br/>Spring Boot"]
        Sessions[("Shared session store<br/>required for replicas")]
        Orders["Order service replicas<br/>Spring Boot"]
        Database[("Durable order database<br/>future milestone")]
        Logs["Central logs / metrics"]

        Gateway -->|"cookie + CSRF"| Bff
        Bff -->|"authorized client state"| Sessions
        Bff -->|"bearer JWT"| Orders
        Orders -->|"owner-filtered data"| Database
        Bff -->|"structured logs"| Logs
        Orders -->|"structured logs"| Logs
    end

    Okta[("Okta<br/>OIDC provider")]

    User -->|"HTTPS"| Frontend
    User -->|"OAuth redirect"| Okta
    Frontend -->|"same protected origin or strict CORS"| Gateway
    Bff -->|"code/token/refresh"| Okta
    Orders -->|"issuer/JWKS validation"| Okta
```

## Container Networking and Ports

```mermaid
flowchart LR
    HostBrowser["Host browser"]

    subgraph ComposeNetwork["Compose network"]
        Frontend["frontend:5173"]
        Bff["bff-service:8080"]
        Orders["order-service:8081"]
        Frontend -. "public endpoint configuration" .-> Bff
        Bff -->|"http://order-service:8081"| Orders
    end

    HostBrowser -->|"http://localhost:5173"| Frontend
    HostBrowser -->|"http://localhost:8080"| Bff
```

| Container | Published port | Internal target | Public exposure |
|---|---:|---|---|
| `frontend` | `5173` | Vite dev/preview server | Browser UI |
| `bff-service` | `8080` | BFF API and OAuth endpoints | Browser and Okta redirect target |
| `order-service` | `8081` | Internal service API | Local diagnostic access only; no intended browser call |

## Security Trust Boundaries

```mermaid
flowchart LR
    BrowserZone["Untrusted browser zone"]
    OktaZone["External identity zone"]

    subgraph App["Application trust zone"]
        Bff["BFF<br/>session + token custodian"]
        Orders["Resource server<br/>claim-derived ownership"]
        Store[("In-memory data")]
        Bff --> Orders
        Orders --> Store
    end

    BrowserZone -->|"cookie + CSRF only"| Bff
    BrowserZone -. "OAuth redirect" .-> OktaZone
    Bff -->|"client secret + protocol calls"| OktaZone
    Orders -->|"issuer metadata / JWKS"| OktaZone
```

## Failure Boundaries

- Okta unavailable: existing sessions with still-valid tokens continue until validation/refresh requires Okta; no new
  login can complete.
- BFF unavailable: frontend preserves no alternative path to the resource server.
- Order service unavailable: BFF returns normalized `503` and does not invent success responses.
- Resource-server `401`: BFF attempts one forced access-token refresh and one replay.
- Container restart: local BFF sessions and in-memory orders are lost and the UI recovers to sign-in.
