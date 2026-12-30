# Okta OAuth2 BFF E-Commerce Orders

A full-stack learning application that keeps Okta tokens on the server using the Backend-for-Frontend pattern.
React uses a cookie-authenticated BFF on port `8080`; the BFF calls a JWT-protected order resource server on port
`8081`.

## Decision: problem / alternatives / chosen approach

| Topic | Decision |
|---|---|
| Problem | Authenticate a React browser without exposing access or refresh tokens to JavaScript |
| Alternatives | Browser-held tokens, direct frontend-to-resource calls, opaque gateway proxy |
| Chosen approach | Confidential Spring OAuth2 client BFF with server-side session and authorized-client storage |
| Refresh behavior | Proactively refresh with 60-second skew and retry a downstream `401` exactly once |
| Local order storage | Thread-safe in-memory repository; orders reset when `order-service` restarts |
| Production evolution | Add shared sessions and a durable database before running multiple replicas |

```mermaid
flowchart LR
    Browser["React :5173"] -->|"session cookie + CSRF"| Bff["BFF :8080"]
    Bff -->|"bearer Okta JWT"| Orders["Order Service :8081"]
    Orders --> Store[("In-memory orders")]
    Browser -->|"OIDC redirect"| Okta["Okta"]
    Bff -->|"code/token/refresh"| Okta
```

## Architecture and layout

| Path | Purpose |
|---|---|
| `backend-service/` | Gradle multi-project backend root |
| `backend-service/bff-service/` | Spring Boot OAuth2 client, session APIs, CSRF, token refresh, downstream client |
| `backend-service/order-service/` | Spring Boot OAuth2 resource server and owner-isolated order repository |
| `frontend/` | React, Vite, TypeScript, and Tailwind browser application |
| `docker-compose.yml` | Local three-container application orchestration |
| `docs/` | Phase 0 requirements, design, architecture, data-flow, and C4 diagrams |

Java packages use neutral, feature-first roots. The main applications remain at
`org.learning.bff.BffServiceApplication` and `org.learning.orders.OrderServiceApplication`.

## Ports

| Service | Host port | Container port |
|---|---:|---:|
| Frontend | `5173` | `80` |
| BFF | `8080` | `8080` |
| Order service | `8081` | `8081` |

Stop another process or change the published host port before starting Compose if one of these ports is occupied.
If the host port mapping changes, also update the Okta URIs, frontend BFF URL, BFF frontend URL, and CORS origin.

## Prerequisites

- Docker with Docker Compose.
- Java 21 for backend development without containers.
- Node.js 24 and npm for frontend development without containers.
- An Okta developer account and a free developer organization.

## Create the Okta Web Application

1. Sign in to the Okta Admin Console.
2. Open **Applications** and choose **Create App Integration**.
3. Select **OIDC - OpenID Connect**, then **Web Application**.
4. Use Authorization Code as the sign-in grant and enable refresh tokens.
5. Set the sign-in redirect URI to:
   `http://localhost:8080/login/oauth2/code/okta`
6. Set the sign-out redirect URI to:
   `http://localhost:5173`
7. Set the trusted origin/base URI to:
   `http://localhost:5173` and `http://localhost:8080` as required by the Okta console flow.
8. Assign the integration to the test user/group.
9. Confirm the authorization server supports `openid profile email offline_access`.
10. Copy the issuer URI, client ID, and client secret into the root `.env` file.

The application currently invalidates the local BFF session on logout. The registered Okta post-logout URI is
included in setup so an Okta end-session logout can be added without changing the integration.

Use an issuer matching the selected identity provider. For a standard Okta custom authorization server, it is
typically:

```text
https://your-okta-domain/oauth2/default
```

Do not combine an Auth0 domain with the Okta `/oauth2/default` suffix. A provider mismatch causes
`/.well-known/openid-configuration` discovery to return `404` and prevents the BFF from starting.

## Configuration

Copy the example and replace only the Okta values:

```bash
cp .env.example .env
```

| Variable | Example/default | Purpose |
|---|---|---|
| `OKTA_ISSUER_URI` | `https://dev-123456.okta.com/oauth2/default` | Okta issuer and JWT validation source |
| `OKTA_CLIENT_ID` | injected secret value | Confidential BFF client ID |
| `OKTA_CLIENT_SECRET` | injected secret value | Confidential BFF client secret |
| `OAUTH_AUDIENCE` | provider API identifier | Optional target API audience; required by Auth0 to issue a resource-server JWT |
| `FRONTEND_URL` | `http://localhost:5173` | CORS origin, login result, logout destination |
| `VITE_BFF_URL` | `http://localhost:8080` | Vite build-time BFF URL |
| `SESSION_COOKIE_SECURE` | `false` locally | Set to `true` for HTTPS |
| `ORDER_SERVICE_URL` | Compose sets `http://order-service:8081` | Internal BFF-to-order URL |

Never commit `.env`, the client secret, browser tokens, refresh tokens, or access tokens.

## Start the complete stack

From `oauth2-client-okta/`:

```bash
docker compose up --build
```

Wait until all health checks pass, then open <http://localhost:5173>. Select **Sign in with Okta**, create an order,
and confirm that the history contains only orders for the signed-in identity.

Expected unauthenticated response:

```bash
curl -i http://localhost:8080/api/user
```

Expected result includes `HTTP/1.1 401` and JSON with code `AUTHENTICATION_REQUIRED`.

## Stop and reset data

```bash
docker compose down
```

The order store and BFF server sessions are in memory. Recreating/restarting either service resets its local state.
No database volume or data-migration step is required in this first milestone.

## Development without containers

Start `order-service` from `backend-service/`:

```bash
export OKTA_ISSUER_URI='https://your-domain/oauth2/default'
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew :order-service:bootRun
```

Start the BFF in another terminal:

```bash
export OKTA_ISSUER_URI='https://your-domain/oauth2/default'
export OKTA_CLIENT_ID='your-client-id'
export OKTA_CLIENT_SECRET='your-client-secret'
export SESSION_COOKIE_SECURE=false
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew :bff-service:bootRun
```

Start the frontend in a third terminal:

```bash
cd frontend
cp .env.example .env.local
npm install
npm run dev
```

## Verification

Backend:

```bash
cd backend-service
JAVA_HOME=$(/usr/libexec/java_home -v 21) ./gradlew spotlessJavaCheck test
```

Frontend:

```bash
cd frontend
npm run lint
npm test
VITE_BFF_URL=http://localhost:8080 npm run build
```

Compose:

```bash
docker compose config
docker compose build
```

## API surface

| Service | Method | Path | Purpose |
|---|---|---|---|
| BFF | GET | `/api/user` | Authenticated browser profile and CSRF bootstrap |
| BFF | POST | `/api/orders` | Create an order |
| BFF | GET | `/api/orders` | List current user's orders |
| BFF | POST | `/api/logout` | Invalidate BFF session |
| Order | POST | `/internal/orders` | Bearer-JWT protected create |
| Order | GET | `/internal/orders` | Bearer-JWT protected owner-scoped list |

Mutating BFF requests require `X-XSRF-TOKEN` copied from the `XSRF-TOKEN` cookie.

## Known gaps and production requirements

- Replace in-memory orders with a durable database and Flyway before production.
- Replace in-process sessions with a shared store before running multiple BFF instances.
- Terminate TLS and keep `SESSION_COOKIE_SECURE=true` in production.
- Enforce internal network policy so browsers cannot call `order-service`.
- Add request idempotency before retrying ambiguous order-create transport failures.
- Add provider end-session logout only after configuring Okta-specific logout behavior.

## Startup troubleshooting

| Symptom | Cause and fix |
|---|---|
| `Unable to resolve Configuration with the provided Issuer` | Verify `OKTA_ISSUER_URI` opens its provider discovery document; do not mix provider domains and issuer path formats |
| Login succeeds but `/api/orders` returns `401` immediately | Set `OAUTH_AUDIENCE` to the Auth0 API Identifier, clear localhost cookies, and sign in again |
| `No qualifying bean ... com.fasterxml.jackson.databind.ObjectMapper` | Rebuild the images; Spring Boot 4 uses Jackson 3's `tools.jackson.databind.json.JsonMapper` |
| Service is unhealthy at `/actuator/health/liveness` | Rebuild from current sources; health subpaths must be permitted by the security filter chain |
