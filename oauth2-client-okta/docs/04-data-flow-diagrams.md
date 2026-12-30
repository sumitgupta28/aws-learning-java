# Data-Flow Diagrams

## 1. OIDC Login and Session Establishment

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant UI as React
    participant BFF as BFF Service
    participant Okta

    User->>UI: Select Sign in with Okta
    UI->>BFF: Navigate /oauth2/authorization/okta
    BFF->>BFF: Create authorization request, state, PKCE/verifier
    BFF-->>User: Redirect to Okta authorize endpoint
    User->>Okta: Authenticate and consent if needed
    Okta-->>BFF: Redirect with authorization code and state
    BFF->>Okta: Exchange code using confidential client
    Okta-->>BFF: ID, access, and refresh tokens
    BFF->>BFF: Store authorized client in server session
    BFF-->>UI: Redirect to frontend with session cookie
    UI->>BFF: GET /api/user (credentials included)
    BFF-->>UI: UserProfile
```

## 2. Profile Read Flow

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant UI as React
    participant BFF as BFF Service
    participant Security as Spring Security

    User->>UI: Open application
    UI->>BFF: GET /api/user with session cookie
    BFF->>Security: Resolve authentication
    alt Valid BFF session
        Security-->>BFF: OIDC principal
        BFF-->>UI: 200 UserProfile
        UI-->>User: Render profile and authenticated navigation
    else Missing or invalid session
        Security-->>BFF: Anonymous
        BFF-->>UI: 401 ErrorResponse
        UI->>UI: Clear authenticated state
        UI-->>User: Render sign-in state
    end
```

## 3. Order Write Flow

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant UI as React
    participant BFF as BFF Service
    participant Okta
    participant Order as Order Service
    participant Repo as Order Repository

    User->>UI: Submit item and quantity
    UI->>UI: Read XSRF-TOKEN cookie
    UI->>BFF: POST /api/orders + session + X-XSRF-TOKEN
    BFF->>BFF: Validate session, CSRF, and request DTO
    BFF->>BFF: Authorize Okta client
    alt Access token expires within 60 seconds
        BFF->>Okta: Refresh token grant
        Okta-->>BFF: New access token
    end
    BFF->>Order: POST /internal/orders + bearer token
    Order->>Order: Verify JWT signature/issuer
    Order->>Order: Derive owner from email or sub
    Order->>Order: Validate and build immutable order
    Order->>Repo: Add order under owner
    Repo-->>Order: Stored order snapshot
    Order-->>BFF: 201 OrderResponse
    BFF-->>UI: 201 OrderResponse
    UI->>BFF: GET /api/orders
    UI-->>User: Show updated list and success state
```

## 4. Order Read Flow

```mermaid
sequenceDiagram
    autonumber
    participant UI as React
    participant BFF as BFF Service
    participant Order as Order Service
    participant Repo as Order Repository

    UI->>BFF: GET /api/orders with session cookie
    BFF->>BFF: Resolve/refresh access token
    BFF->>Order: GET /internal/orders + bearer token
    Order->>Order: Validate JWT and derive owner
    Order->>Repo: findAllByOwner(owner)
    Repo-->>Order: Immutable owner-only snapshot
    Order-->>BFF: 200 OrderResponse[]
    BFF-->>UI: 200 OrderResponse[]
    alt Empty list
        UI-->>UI: Render empty state
    else Non-empty list
        UI-->>UI: Render order cards/table
    end
```

There is no application cache in the initial design. Every BFF read calls `order-service`, whose in-memory repository
serves the current local state.

## 5. Proactive Refresh and One-Retry Flow

```mermaid
sequenceDiagram
    autonumber
    participant BFF as Downstream Client
    participant Manager as OAuth2AuthorizedClientManager
    participant Okta
    participant Order as Order Service

    BFF->>Manager: authorize client with clock skew=60s
    alt Access token valid beyond 60 seconds
        Manager-->>BFF: Existing client
    else Expiring or expired access token
        Manager->>Okta: Refresh token grant
        Okta-->>Manager: New access token
        Manager-->>BFF: Refreshed client
    end
    BFF->>Order: Request with bearer token
    alt 2xx/4xx other than 401
        Order-->>BFF: Normal response
    else 401 Unauthorized
        BFF->>Manager: Force authorization refresh
        alt Refresh succeeds
            Manager->>Okta: Refresh token grant
            Okta-->>Manager: New access token
            Manager-->>BFF: New client
            BFF->>Order: Retry original request once
            alt Retry succeeds
                Order-->>BFF: Response
            else Retry returns 401
                Order-->>BFF: 401
                BFF-->>BFF: Map to browser 401
            end
        else Refresh fails
            Manager-->>BFF: OAuth2AuthorizationException
            BFF-->>BFF: Map to browser 401
        end
    end
```

## 6. CSRF Failure and Authentication Recovery

```mermaid
flowchart TD
    Start["React mutating request"] --> Session{"BFF session valid?"}
    Session -->|"no"| Unauthorized["401"]
    Unauthorized --> Reset["Clear profile/order state"]
    Reset --> SignIn["Render sign-in"]

    Session -->|"yes"| Cookie{"CSRF cookie/header match?"}
    Cookie -->|"no"| Forbidden["403"]
    Forbidden --> Recover["Reload session/bootstrap safely"]
    Recover --> RetryPrompt["Prompt user to retry"]

    Cookie -->|"yes"| Process["Process API request"]
```

## 7. Logout Flow

```mermaid
sequenceDiagram
    autonumber
    actor User
    participant UI as React
    participant BFF as BFF Service
    participant Session as Server Session

    User->>UI: Select logout
    UI->>BFF: POST /api/logout + X-XSRF-TOKEN
    BFF->>Session: Invalidate BFF session and authorized client
    BFF-->>UI: 204 No Content
    UI->>UI: Clear profile and order state
    UI-->>User: Render signed-out view
```

Local logout clears application session state. Okta browser single-sign-on may still remember the user unless
provider end-session logout is added in a later production-hardening change.

## 8. Error Mapping Flow

```mermaid
flowchart LR
    Resource["Order service result"] --> Map{"Status/type"}
    Map -->|"400/validation"| E400["Propagate normalized 400"]
    Map -->|"401"| Refresh{"Refresh attempted?"}
    Refresh -->|"no"| Retry["Refresh and retry once"]
    Retry --> Resource
    Refresh -->|"yes"| E401["401: sign-in required"]
    Map -->|"5xx/timeout"| E503["503: service temporarily unavailable"]
    Map -->|"unexpected"| E500["500: unexpected service failure"]
    E400 --> Json["ErrorResponse JSON"]
    E401 --> Json
    E503 --> Json
    E500 --> Json
```
