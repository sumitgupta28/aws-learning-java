# Okta Setup Guide

Complete this identity-provider setup before running the application. The BFF is a confidential server-side
application; the React browser application must never receive the client secret, access token, or refresh token.

## 1. Values to Collect

| Variable | Where to obtain it | Local example |
|---|---|---|
| `OKTA_ISSUER_URI` | Okta authorization server **Issuer URI** | `https://dev-123456.okta.com/oauth2/default` |
| `OKTA_CLIENT_ID` | OIDC web application **Client ID** | Okta-generated value |
| `OKTA_CLIENT_SECRET` | OIDC web application **Client Secret** | Okta-generated value |
| `OAUTH_AUDIENCE` | Authorization server **Audience** | `api://default` |

Do not use the Okta organization URL without the authorization-server path unless that exact value is returned as
the discovery document's `issuer`.

## 2. Verify the Authorization Server

1. In the Okta Admin Console, open **Security → API → Authorization Servers**.
2. Open the **default** server or create a custom authorization server.
3. Confirm:
   - the server status is **Active**;
   - the **Issuer URI** is the exact value you will use for `OKTA_ISSUER_URI`;
   - the **Audience** is the exact value you will use for `OAUTH_AUDIENCE`;
   - the access token is JWT based.
4. Add or confirm these scopes:
   - `openid`
   - `profile`
   - `email`
   - `offline_access`
5. Add access policies/rules that permit the BFF application and the selected test users to request these scopes.

Before continuing, verify discovery:

```bash
curl "$OKTA_ISSUER_URI/.well-known/openid-configuration"
```

The response must be HTTP `200`, and its `issuer` must exactly match `OKTA_ISSUER_URI`.

## 3. Create the OIDC Web Application

1. Open **Applications → Applications**.
2. Select **Create App Integration**.
3. Choose:
   - **OIDC - OpenID Connect**
   - **Web Application**
4. Give the integration a descriptive name such as `OAuth2 BFF Orders`.
5. Enable:
   - **Authorization Code**
   - **Refresh Token**
6. Configure these URIs exactly:

| Setting | Local value |
|---|---|
| Sign-in redirect URI | `http://localhost:8080/login/oauth2/code/okta` |
| Sign-out redirect URI | `http://localhost:5173` |

Do not substitute the React URL for the sign-in redirect. The callback is handled by the BFF on port `8080`, not by
the frontend on port `5173`.

7. Assign the integration to the users/groups that will test the application.
8. Copy the generated client ID and client secret.
9. Confirm the application is authorized to use the selected authorization server and requested scopes.

## 4. Configure Trusted Origins

Open **Security → API → Trusted Origins** and add an origin for local development:

| Type | Origin |
|---|---|
| Redirect | `http://localhost:5173` |
| CORS | `http://localhost:5173` |

If the Okta console prevents separate entries, create one trusted origin with both CORS and Redirect enabled.
The BFF-to-Okta server calls and BFF-to-order-service calls are not browser CORS requests.

## 5. Configure the Application

From the project root:

```bash
cd oauth2-client-okta
cp .env.example .env
```

Set:

```env
OKTA_ISSUER_URI=https://dev-123456.okta.com/oauth2/default
OKTA_CLIENT_ID=your-okta-client-id
OKTA_CLIENT_SECRET=your-okta-client-secret
OAUTH_AUDIENCE=api://default
FRONTEND_URL=http://localhost:5173
VITE_BFF_URL=http://localhost:8080
SESSION_COOKIE_SECURE=false
```

`SESSION_COOKIE_SECURE=false` is for plain HTTP on localhost only. Set it to `true` when the application is served
through HTTPS.

## 6. Start and Verify

```bash
docker compose up --build
```

Verify service startup:

```bash
curl http://localhost:8080/actuator/health/liveness
curl http://localhost:8081/actuator/health/liveness
```

Both responses must be HTTP `200`.

Open <http://localhost:5173> and select **Sign in with Okta**. The expected flow is:

```mermaid
sequenceDiagram
    actor User
    participant Frontend
    participant BFF
    participant Okta

    User->>Frontend: Select sign in
    Frontend->>BFF: Open /oauth2/authorization/okta
    BFF->>Okta: Authorization Code request
    Okta-->>BFF: Redirect to /login/oauth2/code/okta
    BFF->>Okta: Exchange code using client secret
    Okta-->>BFF: ID token, access JWT, refresh token
    BFF-->>Frontend: Redirect with server-side session cookie
```

## 7. Preflight Checklist

- [ ] The issuer discovery URL returns `200`.
- [ ] Discovery's `issuer` exactly equals `OKTA_ISSUER_URI`.
- [ ] The OIDC integration is a **Web Application**, not an M2M/custom API client.
- [ ] Authorization Code and Refresh Token grants are enabled.
- [ ] Sign-in redirect URI is `http://localhost:8080/login/oauth2/code/okta`.
- [ ] Sign-out redirect URI is `http://localhost:5173`.
- [ ] `offline_access`, `openid`, `profile`, and `email` are allowed.
- [ ] The BFF client is assigned to the selected test user.
- [ ] `OKTA_CLIENT_SECRET` remains server-side and is not copied into frontend configuration.
- [ ] `OAUTH_AUDIENCE` matches the authorization server/resource API audience exactly.

## Common Failures

| Symptom | Likely cause | Corrective action |
|---|---|---|
| BFF startup: OIDC discovery `404` | Issuer is incorrect or combines provider formats | Use the authorization server's exact Issuer URI |
| Provider: callback URL mismatch | Redirect URI is not registered exactly | Add `http://localhost:8080/login/oauth2/code/okta` |
| Login completes but `/api/orders` returns `401` | Access token has no/mismatched API audience | Set `OAUTH_AUDIENCE` to the authorization server audience exactly |
| Provider: `invalid_request` or “not authorized to access resource server” | Client is not allowed to request the configured API/audience | Update authorization-server access policy and authorize the web app |
| CORS error from frontend | Trusted origin/CORS is absent or frontend URL changed | Add the exact origin `http://localhost:5173` |
| `/api/user` returns `401` after an otherwise successful callback | Callback request failed or stale session data remains | Inspect BFF logs, clear localhost cookies, and sign in again |
| Cookie is not sent | `Secure` cookie used over plain HTTP | Use `SESSION_COOKIE_SECURE=false` only for local HTTP |

## Auth0 Compatibility Notes

This project is configured for Okta terminology but also works with an Auth0 tenant through standard OIDC settings.
When using Auth0:

1. The issuer is the tenant root with a trailing slash, for example:
   `https://your-tenant.us.auth0.com/`.
2. Do not append Okta's `/oauth2/default`.
3. Create a **Regular Web Application** for the BFF.
4. Create an Auth0 API and use its **Identifier** for `OAUTH_AUDIENCE`.
5. Authorize the Regular Web Application for that API under the API's application access settings.
6. Add the same callback/logout/web-origin URLs shown above.
7. A Custom API Client/Machine-to-Machine application is not the BFF login client.

After changing provider configuration, clear cookies for ports `5173` and `8080`, recreate the containers if `.env`
changed, and perform a fresh login:

```bash
docker compose up -d --force-recreate bff-service order-service frontend
```

## Security Notes

- Never put `OKTA_CLIENT_SECRET` in `VITE_*` variables; Vite exposes those values to browser code.
- Do not log authorization codes, access tokens, refresh tokens, ID tokens, cookies, or client secrets.
- Keep `.env` untracked.
- Use HTTPS and `SESSION_COOKIE_SECURE=true` outside localhost.
