# Phase 0: C4 Diagrams

These proposed logical views use standard Mermaid flowcharts and a class diagram for Level 4. Deployment and
request semantics are detailed in [architecture](./03-architecture-diagrams.md) and
[data flows](./04-data-flow-diagrams.md).

## Level 1: System context

```mermaid
flowchart TB
    developer(["Developer or SRE<br/>[Person]<br/>Verifies health and failures"])
    kubelet(["Kubernetes kubelet<br/>[Kubernetes actor]<br/>Runs health probes"])
    client(["API client<br/>[Person or system]<br/>Uses normal application traffic"])

    subgraph system["Kubernetes Probes Demo [Software System]"]
        app["Kubernetes probes application<br/>[Spring Boot / Java 21+]<br/>Demonstrates lifecycle health"]
    end

    postgres["PostgreSQL 16<br/>[External datastore]<br/>Supports migration and readiness checks"]

    developer -->|"Calls API and reads logs [HTTP/CLI]"| app
    kubelet -->|"Runs three probes [HTTP]"| app
    client -->|"Calls hello endpoint [HTTP]"| app
    app -->|"Migrates and checks database [JDBC]"| postgres

    classDef person fill:#08427b,stroke:#052e56,color:#ffffff;
    classDef system fill:#1168bd,stroke:#0b4884,color:#ffffff;
    classDef external fill:#666666,stroke:#444444,color:#ffffff;
    classDef datastore fill:#30475e,stroke:#1d2c3b,color:#ffffff;
    class developer,kubelet,client person;
    class app system;
    class postgres datastore;
```

## Level 2: Container diagram

```mermaid
flowchart TB
    developer(["Developer or SRE<br/>[Person]<br/>Runs and inspects checks"])
    kubelet(["Kubelet<br/>[Kubernetes actor]<br/>Executes probes"])
    client(["API client<br/>[Person or system]<br/>Calls normal endpoint"])

    subgraph system["Kubernetes Probes Demo [Software System]"]
        app["Application container<br/>[Spring Boot 4.2.1 / Java 21+]<br/>Hosts API, health groups and logging"]
        migration["Flyway migration set<br/>[SQL resources]<br/>Initializes the database"]
        console["Console log stream<br/>[stdout]<br/>Records Actuator requests"]
        service["Kubernetes Service<br/>[Cluster networking]<br/>Routes ready pod traffic"]
    end

    database[("PostgreSQL 16<br/>[Relational database]<br/>Stores demo records")]
    secret[("Database secret<br/>[Environment or Kubernetes Secret]<br/>Supplies connection settings")]

    developer -->|"Starts and verifies [CLI]"| app
    kubelet -->|"Calls startup probe [HTTP]"| app
    kubelet -->|"Calls readiness probe [HTTP]"| app
    kubelet -->|"Calls liveness probe [HTTP]"| app
    client -->|"Calls normal API [HTTP]"| service
    service -->|"Routes ready requests"| app
    app -->|"Loads connection values"| secret
    migration -->|"Applies V1 schema"| database
    app -->|"Checks readiness [JDBC]"| database
    app -->|"Writes structured messages"| console
    developer -->|"Reads terminal or pod logs"| console

    classDef person fill:#08427b,stroke:#052e56,color:#ffffff;
    classDef system fill:#1168bd,stroke:#0b4884,color:#ffffff;
    classDef external fill:#666666,stroke:#444444,color:#ffffff;
    classDef datastore fill:#30475e,stroke:#1d2c3b,color:#ffffff;
    class developer,kubelet,client person;
    class app,migration,console,service system;
    class database,secret datastore;
```

## Level 3: Component diagram

```mermaid
flowchart TB
    caller(["API client or kubelet<br/>[Actor]<br/>Calls API or Actuator"])
    database[("PostgreSQL 16<br/>[Database]<br/>Stores probe records")]
    console["Console<br/>[Log sink]<br/>Receives completion events"]

    subgraph app["Application Container [Container]"]
        hello["Hello controller<br/>[Controller]<br/>Handles normal traffic"]
        dependencyController["Dependency controller<br/>[Controller]<br/>Changes and reads demo state"]
        dependencyService["Dependency state service<br/>[Service]<br/>Owns pod-local state"]
        probeService["Probe service<br/>[Service]<br/>Coordinates verification use cases"]
        probeRepository["Probe repository<br/>[Repository]<br/>Reads persisted records"]
        model["Probe record<br/>[JPA model]<br/>Maps the verification row"]
        filter["Actuator logging filter<br/>[Servlet filter]<br/>Logs final request outcomes"]
        actuator["Actuator health endpoint<br/>[Spring Boot]<br/>Evaluates configured groups"]
        indicator["Simulated health indicator<br/>[Health contributor]<br/>Converts state to health"]
    end

    caller -->|"Calls /api/hello"| hello
    caller -->|"Changes dependency state"| dependencyController
    caller -->|"Calls /actuator/**"| filter
    hello -->|"Invokes service"| probeService
    dependencyController -->|"Changes state"| dependencyService
    probeService -->|"Reads data"| probeRepository
    probeRepository -->|"Maps rows"| model
    probeRepository -->|"Uses JDBC/JPA"| database
    filter -->|"Continues request"| actuator
    actuator -->|"Evaluates readiness"| indicator
    indicator -->|"Reads state"| dependencyService
    actuator -->|"Checks database"| database
    filter -->|"Logs completion"| console

    classDef person fill:#08427b,stroke:#052e56,color:#ffffff;
    classDef system fill:#1168bd,stroke:#0b4884,color:#ffffff;
    classDef datastore fill:#30475e,stroke:#1d2c3b,color:#ffffff;
    class caller person;
    class hello,dependencyController,dependencyService,probeService,probeRepository,model,filter,actuator,indicator,console system;
    class database datastore;
```

## Level 4: Code diagram

```mermaid
classDiagram
    class DependencyController {
        +DependencyStateResponse getState()
        +DependencyStateResponse updateState(DependencyStateRequest request)
    }

    class DependencyStateService {
        -AtomicReference~DependencyState~ state
        +DependencyState currentState()
        +DependencyState update(DependencyState state)
    }

    class SimulatedDependencyHealthIndicator {
        -DependencyStateService service
        +Health health()
    }

    class ActuatorRequestLoggingFilter {
        +doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
    }

    class HelloController {
        +HelloResponse hello()
    }

    class ProbeService {
        +HelloResponse hello()
    }

    class ProbeRepository {
        <<interface>>
        +long count()
    }

    class DependencyStateRequest {
        <<record>>
        +DependencyState state
    }

    class DependencyStateResponse {
        <<record>>
        +DependencyState state
    }

    class HelloResponse {
        <<record>>
        +String message
    }

    DependencyController --> DependencyStateService : uses
    DependencyController ..> DependencyStateRequest : receives
    DependencyController ..> DependencyStateResponse : returns
    SimulatedDependencyHealthIndicator --> DependencyStateService : reads
    HelloController --> ProbeService : uses
    ProbeService --> ProbeRepository : reads
    ProbeService ..> HelloResponse : returns
```

The exact dependency-state enum, package-qualified health API, and final Spring Boot 4 types will be confirmed from
resolved dependencies during implementation. No Spring Boot 3 type names are assumed by the Phase 0 contract.
