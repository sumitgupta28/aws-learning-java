# Phase 0: Requirements

This document specifies the proposed `kubernetes-probs` module. No application code, build configuration,
database migration, Docker configuration, or Kubernetes manifest is implemented yet.

## Decision: problem / alternatives / chosen approach

- **Problem:** A Spring Boot service needs Kubernetes probes that distinguish process health from dependency
  readiness, while making every probe invocation observable.
- **Alternatives:** Use one undifferentiated health endpoint for all probes, use shell/TCP probes without application
  state, or restart the process whenever a dependency is temporarily unavailable.
- **Chosen approach:** Use Spring Boot Actuator health groups. Liveness represents local process health only;
  readiness includes PostgreSQL and a simulated downstream dependency. A servlet filter records every Actuator HTTP
  request and its response status and duration.

## Functional requirements

| ID | Requirement |
|---|---|
| FR-01 | Build a Spring Boot 4.2.1 application with Gradle Groovy DSL and a Java 21+ toolchain. |
| FR-02 | Expose `GET /api/hello` for normal-traffic verification. |
| FR-03 | Expose Spring Boot Actuator health endpoints at `/actuator/health`, `/actuator/health/liveness`, and `/actuator/health/readiness`. |
| FR-04 | Configure the `liveness` group with `livenessState` only. A database or downstream failure must not make this endpoint unhealthy. |
| FR-05 | Configure the `readiness` group with `readinessState`, `db`, and the custom dependency indicator. |
| FR-06 | Provide a deliberately simple control API or toggle for the simulated dependency. Switching it to unhealthy must produce readiness `DOWN` and HTTP 503 while liveness remains `UP`. |
| FR-07 | Persist a small verification model in PostgreSQL. Flyway applies `V1__init.sql` during startup, and the `db` health contributor verifies database availability. |
| FR-08 | Intercept `/actuator/**` through a servlet `OncePerRequestFilter`. Log timestamp, method, URI, response status, and duration for every completed request. |
| FR-09 | Emit Actuator request logs at `INFO` for 2xx responses and `WARN` for every non-2xx response. The log entry must be written to the console. |
| FR-10 | Provide Docker Compose with PostgreSQL 16 and Kubernetes manifests containing startup, readiness, and liveness probes. |
| FR-11 | Provide local `curl` and cluster `kubectl` verification commands, including expected 200/503 behavior and console-log inspection. |

### Error and empty states

- Probe responses use Spring Boot Actuator's standard `UP`/`DOWN` payload and HTTP 200/503 behavior.
- The demo dependency control endpoint must reject invalid request states with a structured client error rather than
  silently changing state.
- The health responses may expose details in the local demo. Production deployments should use
  `when_authorized` unless limited access is enforced separately.
- Database unavailability during startup may delay successful readiness. Flyway startup failures must remain visible
  in application logs and prevent the application from reporting ready.

## Non-functional requirements

| Area | Proposed target |
|---|---|
| Startup | `startupProbe` covers JVM/Spring startup and Flyway migrations before liveness or readiness probing begins. Initial local target: complete within 180 seconds. |
| Probe latency | Endpoints should normally complete within 2 seconds; Kubernetes `timeoutSeconds` is 2 or 3 seconds. Slow dependencies must be bounded by database or framework timeouts. |
| Availability | Readiness removes a pod from traffic during dependency outages. Liveness remains local so transient PostgreSQL faults do not trigger avoidable restarts. |
| Observability | Every `/actuator/**` response produces one structured console event, including failures and probe requests. No credentials or datasource URLs are logged. |
| Security | Secrets are supplied by environment variables and Kubernetes Secrets, never committed. Actuator is not exposed publicly; production should restrict network access and use authorization. |
| Reliability | Flyway migration state and the initial table are the source of truth. Startup must not silently disable Flyway or replace `validate`/migration with Hibernate schema mutation. |
| Testability | Local Docker Compose and Kubernetes use the same endpoint contracts and environment variable names. |
| Maintainability | Packages are layered, constructor injection is mandatory, DTOs are records, and controllers do not access repositories directly. |

## Local versus cluster parity

| Capability | Local Docker Compose / Gradle | Kubernetes deployment | Parity or limitation |
|---|---|---|---|
| Application | Spring Boot on the host or in a container | Spring Boot Deployment container | Same executable and configuration keys. |
| PostgreSQL | PostgreSQL 16 container | PostgreSQL service supplied separately or by approved infrastructure | Same JDBC/Flyway contract; managed availability, TLS, backups, and failover differ. |
| Health endpoints | Direct `curl` to `localhost:8080` | HTTP probes inside the cluster | Same paths and status semantics. |
| Database credentials | Environment variables or local defaults | Kubernetes Secret references | Same application keys; Kubernetes secret delivery and rotation differ. |
| Dependency failure | Toggle through the demo endpoint | Toggle by sending a request to the Service/pod | Same in-memory state, but state is per pod and resets after restart. |
| Logs | Terminal or container stdout | `kubectl logs` from pod stdout | Same logging pattern; aggregation and retention are cluster concerns. |
| Lifecycle | Manual start/stop and restart | `startupProbe`, `readinessProbe`, and `livenessProbe` | Kubernetes adds automated traffic removal and process restart. |
| Management port | Main port by default; optional documented `8081` | Main port by default; optional separate management port is a deployment decision | Endpoint behavior is identical, but probe/container ports must match the selected configuration. |

## Phase 0 assumptions and approval decisions

1. Spring Boot `4.2.1`, Java 21+, and Gradle Groovy DSL are the required baseline exactly as requested.
2. The custom dependency state is intentionally in-memory and demo-only; a future external dependency indicator
   would replace it.
3. The readiness group contains only `readinessState`, `db`, and the custom indicator; contributors are not implicitly
   added to the group.
4. Health detail is `always` for the local demo. Production authorization and network restrictions require an
   explicit deployment decision.
5. The liveness path is reused for `startupProbe` to avoid allowing database readiness to restart a container
   during startup. The startup threshold must cover the largest approved Flyway migration window.
6. The exact Spring Boot 4 health-contributor package name will be verified from the resolved application
   dependencies during implementation; no incompatible Spring Boot 3 package name is authorized here.

Continue with [design](./02-design-document.md), [architecture](./03-architecture-diagrams.md),
[flows](./04-data-flow-diagrams.md), and [C4 diagrams](./05-c4-diagrams.md).
