# Phase 0: Architecture Diagrams

These are proposed deployment views for the `kubernetes-probs` module. The design contract is in
[02-design-document](./02-design-document.md).

## Local architecture

```mermaid
flowchart TB
    developer(["Developer<br/>[Person]<br/>Runs and verifies the demo"])

    subgraph local["Developer Machine [Local Environment]"]
        client["curl<br/>[CLI]<br/>Calls APIs and probes"]
        app["Kubernetes probes application<br/>[Spring Boot 4.2.1 / Java 21+]<br/>Serves API and Actuator health"]
        logs["Console<br/>[stdout]<br/>Receives Actuator request logs"]
        pg[("PostgreSQL 16<br/>[Docker container]<br/>Stores verification records")]
        migrations["Flyway migrations<br/>[SQL resources]<br/>Applies schema at startup"]
    end

    developer --> client
    client -->|"API and health requests [HTTP]"| app
    app -->|"SQL validation and health [JDBC]"| pg
    app -->|"Emits request completion events"| logs
    migrations -->|"Applied during startup"| pg

    classDef person fill:#08427b,stroke:#052e56,color:#ffffff;
    classDef system fill:#1168bd,stroke:#0b4884,color:#ffffff;
    classDef datastore fill:#30475e,stroke:#1d2c3b,color:#ffffff;
    class developer person;
    class client,app,logs,migrations system;
    class pg datastore;
```

Local defaults allow fast startup, while environment variables override PostgreSQL connectivity. The demo
dependency state is process-local and resets when the application restarts.

## Kubernetes architecture

```mermaid
flowchart TB
    operator(["Operator or SRE<br/>[Person]<br/>Inspects health and incidents"])
    caller["Application or test client<br/>[External caller]<br/>Uses the API"]

    subgraph cluster["Kubernetes Cluster [System Boundary]"]
        kube["Kubelet<br/>[Kubernetes agent]<br/>Executes startup, readiness and liveness probes"]
        service["Service<br/>[Kubernetes Service]<br/>Routes ready application traffic"]

        subgraph deployment["Deployment"]
            pods["Application pod replicas<br/>[Spring Boot containers]<br/>Serve API and Actuator"]
        end

        secret[("Kubernetes Secret<br/>[Secret store]<br/>DB_URL, DB_USERNAME, DB_PASSWORD")]
        logs["Pod stdout<br/>[Console logs]<br/>Receives Actuator request logs"]
        postgres[("PostgreSQL 16<br/>[Database service]<br/>Stores verification records")]
    end

    kube -->|"Startup and liveness [HTTP]"| pods
    kube -->|"Readiness [HTTP]"| pods
    kube -->|"Tracks ready endpoints"| service
    service -->|"Routes normal traffic [HTTP]"| pods
    caller -->|"Calls Service [HTTP]"| service
    pods -->|"Read Secret environment"| secret
    pods -->|"SQL and health checks [JDBC]"| postgres
    pods -->|"Writes request events"| logs
    operator -->|"kubectl get, describe, logs"| kube

    classDef person fill:#08427b,stroke:#052e56,color:#ffffff;
    classDef system fill:#1168bd,stroke:#0b4884,color:#ffffff;
    classDef datastore fill:#30475e,stroke:#1d2c3b,color:#ffffff;
    class operator,caller person;
    class kube,service,pods,logs system;
    class secret,postgres datastore;
```

`startupProbe` prevents liveness restarts until the application has enough time to start and apply Flyway. Once the
startup gate succeeds, readiness determines whether Service traffic is sent to the pod, and liveness determines
whether the kubelet restarts the container.

## Internal application architecture

```mermaid
flowchart LR
    subgraph web["HTTP Boundary"]
        controller["Controllers<br/>[Controller package]<br/>Hello and demo dependency APIs"]
        filter["Actuator request filter<br/>[OncePerRequestFilter]<br/>Logs completed Actuator requests"]
        actuator["Actuator health endpoints<br/>[Spring Boot]<br/>Aggregates health groups"]
    end

    subgraph business["Business Layer"]
        service["Services<br/>[Service package]<br/>Own state and use cases"]
        health["Custom health indicator<br/>[Health contributor]<br/>Maps dependency state to health"]
    end

    subgraph data["Data and API Types"]
        dto["DTO records<br/>[DTO package]"]
        model["JPA model<br/>[Model package]"]
        repository["Repositories<br/>[Repository package]"]
        pg[("PostgreSQL<br/>[Database]")]
    end

    controller -->|"Uses records"| dto
    controller -->|"Invokes use cases"| service
    service --> repository
    repository -->|"Persists and queries"| model
    repository -->|"Uses JDBC/JPA"| pg
    health -->|"Reads dependency state"| service
    actuator -->|"Includes health contributors"| health
    filter -->|"Wraps requests after routing"| actuator

    classDef system fill:#1168bd,stroke:#0b4884,color:#ffffff;
    classDef datastore fill:#30475e,stroke:#1d2c3b,color:#ffffff;
    class controller,filter,actuator,service,health,dto,model,repository system;
    class pg datastore;
```

No controller directly accesses a repository. The custom health contributor reads through a service boundary, and
the filter observes Actuator rather than duplicating health logic.

