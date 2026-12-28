# Phase 0: Data Flow Diagrams

These proposed flows describe the observable behavior of startup, probes, dependency failure, and Actuator request
logging. See [design](./02-design-document.md) for the detailed contracts.

## Startup and Flyway flow

```mermaid
sequenceDiagram
    autonumber
    actor Kubelet
    participant App as Spring Boot container
    participant Flyway
    participant DB as PostgreSQL
    participant Actuator
    Kubelet->>App: Execute process
    App->>Flyway: Initialize migrations
    Flyway->>DB: Validate and apply V1__init.sql
    DB-->>Flyway: Migration committed
    Flyway-->>App: Startup migration complete
    App->>Actuator: Start web health endpoints
    loop Until success or startup failure threshold
        Kubelet->>Actuator: GET liveness startup probe
        Actuator-->>Kubelet: 200 UP
    end
    Note over Kubelet,Actuator: Failure window covers JVM startup and Flyway migrations.
```

If Flyway or datasource startup fails before endpoints are available, the startup probe continues to fail. The
kubelet restarts the container only after the configured startup threshold is exhausted.

## Healthy readiness and liveness flow

```mermaid
sequenceDiagram
    autonumber
    participant Kubelet
    participant Filter as Actuator logging filter
    participant Actuator
    participant Dependency as Simulated dependency
    participant DB as PostgreSQL
    Kubelet->>Filter: GET readiness
    Filter->>Actuator: Continue request
    Actuator->>Dependency: Check custom indicator
    Dependency-->>Actuator: UP
    Actuator->>DB: Execute db health contributor query
    DB-->>Actuator: Connection valid
    Actuator-->>Filter: 200 UP
    Filter-->>Kubelet: 200 UP
    Filter->>Filter: INFO log with status and duration
    Kubelet->>Filter: GET liveness
    Filter->>Actuator: Continue request
    Actuator-->>Filter: 200 UP from livenessState
    Filter-->>Kubelet: 200 UP
    Filter->>Filter: INFO log with status and duration
```

Liveness does not invoke the database or custom dependency contributor because the group includes `livenessState`
only.

## Simulated dependency failure flow

```mermaid
sequenceDiagram
    autonumber
    actor Operator
    participant API as Dependency controller
    participant State as Dependency state service
    participant Health as Custom health indicator
    participant Actuator
    participant Kubelet
    Operator->>API: PUT dependency state DOWN
    API->>State: Set simulated dependency DOWN
    State-->>API: Accepted state
    API-->>Operator: 200 accepted
    Kubelet->>Actuator: GET readiness
    Actuator->>Health: Read readiness contributor
    Health->>State: Read state
    State-->>Health: DOWN
    Health-->>Actuator: DOWN
    Actuator-->>Kubelet: 503 readiness DOWN
    Kubelet->>Actuator: GET liveness
    Actuator-->>Kubelet: 200 liveness UP
    Note over Actuator,Kubelet: Pod leaves Service traffic but is not restarted.
```

The controller accepts only `UP` or `DOWN`. The state is pod-local, so each replica can be toggled independently.

## Database failure and recovery flow

```mermaid
sequenceDiagram
    autonumber
    actor Operator
    participant DB as PostgreSQL
    participant Actuator
    participant Filter as Actuator logging filter
    participant Kubelet
    Operator->>DB: Stop database
    Kubelet->>Filter: GET readiness
    Filter->>Actuator: Continue request
    Actuator->>DB: Health query
    DB-->>Actuator: Connection failure
    Actuator-->>Filter: 503 readiness DOWN
    Filter->>Filter: WARN log with status and duration
    Filter-->>Kubelet: 503
    Kubelet->>Actuator: GET liveness
    Actuator-->>Kubelet: 200 liveness UP
    Operator->>DB: Start database
    Kubelet->>Actuator: GET readiness
    Actuator->>DB: Health query
    DB-->>Actuator: Healthy
    Actuator-->>Kubelet: 200 readiness UP
```

Liveness is intentionally isolated from JDBC failures. Kubernetes removes the pod from ready endpoints while the
database is unavailable and re-adds it after readiness recovers.

## Actuator request logging flow

```mermaid
flowchart TB
    request["HTTP request<br/>/actuator/**"]
    decision{"URI starts with /actuator?"}
    chain["Servlet filter chain"]
    response["HTTP response status"]
    success{"Status is 2xx?"}
    info["Log INFO<br/>timestamp, method, URI, status, duration"]
    warn["Log WARN<br/>timestamp, method, URI, status, duration"]
    client["Response returned to client"]
    api["Normal filter chain<br/>No Actuator log"]

    request --> decision
    decision -->|"Yes"| chain
    chain --> response
    response --> success
    success -->|"Yes"| info
    success -->|"No"| warn
    info --> client
    warn --> client
    decision -->|"No"| api
    api --> client
```

The filter must log the final status without altering the response body or exception propagation. A request is
logged once; the absolute elapsed time is measured with a monotonic clock.

