# Architecture Diagrams

## Local Architecture

```mermaid
flowchart TB
    subgraph Client["Client Boundary"]
        Curl["curl / API Client<br/>[Client]<br/>Checkout and lookup"]
    end

    subgraph Local["Local Runtime [Single Spring Boot Process]"]
        Web["Web Layer<br/>[Spring MVC]<br/>Order REST endpoints"]
        App["Application Layer<br/>[Java Services]<br/>Facade, mediator, workflow"]
        Patterns["Pattern Components<br/>[Java]<br/>23 GoF implementations"]
        Domains["Domain Layer<br/>[Records and Services]<br/>Order, inventory, payment"]
        Store[("In-Memory Stores<br/>[Concurrent Maps]<br/>Orders, reservations, flyweights")]
        Events["Event Bus<br/>[Spring Application Events]<br/>Synchronous observers"]
        Actuator["Observability<br/>[Spring Boot Actuator]<br/>Health and metrics"]
        Web --> App
        App --> Patterns
        App --> Domains
        Domains --> Store
        Domains --> Events
        Actuator -. monitors .-> App
    end

    Curl -->|"HTTP / JSON"| Web
```

The local process has no required database, queue, cache server, or external account. Simulated adapters
implement the same narrow contracts intended for production connectors.

## Production-Oriented Architecture

```mermaid
flowchart TB
    U["Customer / Operator<br/>[Client]"]
    GW["API Gateway<br/>[Managed Edge]<br/>TLS, auth, throttling"]

    subgraph Compute["Order Platform Runtime"]
        APP["Backend Service<br/>[Spring Boot 4 / Java 25]<br/>Order workflow and patterns"]
        OBS["Observability Plane<br/>[Logs, Metrics, Traces]<br/>Operational telemetry"]
    end

    subgraph Data["State and Messaging Plane"]
        DB[("Order Database<br/>[Relational]<br/>Orders, lines, reservations, payments")]
        CACHE[("Catalog Cache<br/>[Distributed Cache]<br/>Bounded product metadata")]
        MQ["Event Broker<br/>[Managed Queue]<br/>Lifecycle and analytics events"]
        SECRET[("Secret Manager<br/>[Managed Secrets]<br/>Gateway and ERP credentials")]
    end

    subgraph External["External Systems"]
        PAY["Payment Gateway<br/>[SaaS]<br/>Charge and refund"]
        ERP["Legacy ERP<br/>[Enterprise System]<br/>Order synchronization"]
        NOTIFY["Notification Providers<br/>[External]<br/>Email, SMS, webhook"]
    end

    U -->|"HTTPS"| GW
    GW -->|"Authenticated JSON"| APP
    APP --> DB
    APP --> CACHE
    APP --> MQ
    APP --> SECRET
    APP -->|"Adapter calls"| PAY
    APP -->|"Legacy contract"| ERP
    APP -->|"Bridged delivery"| NOTIFY
    APP --> OBS
```

## Layered Runtime View

```mermaid
flowchart TB
    REST["REST Controllers"] --> FACADE["Checkout Facade"]
    FACADE --> TEMPLATE["Template Checkout Workflow"]
    TEMPLATE --> MEDIATOR["Workflow Mediator"]
    MEDIATOR --> VALIDATION["Validation Chain<br/>Strategy<br/>Interpreter"]
    MEDIATOR --> COMMANDS["Reserve / Charge / Refund Commands"]
    MEDIATOR --> OBSERVERS["Lifecycle Event Observers"]
    COMMANDS --> ORDER["Order Service"]
    COMMANDS --> INVENTORY["Inventory Service"]
    COMMANDS --> PAYMENT["Payment Service"]
    ORDER --> MODEL["Builder / Composite / State / Memento"]
    INVENTORY --> CATALOG["Proxy / Flyweight"]
    PAYMENT --> DECORATORS["Decorator / Adapter / Abstract Factory"]
```

## Deployment Boundary

```mermaid
flowchart LR
    subgraph Repo["core-java-design-patterns"]
        Docs["docs/<br/>Phase 0 documentation"]
        Readme["README.md and CHANGELOG.md<br/>Project-level reference"]
        subgraph Backend["backend-service/"]
            Build["Gradle Groovy DSL"]
            Source["Java source and tests"]
            Resources["Configuration and static specs"]
        end
    end
```

The root project documentation remains separate from backend build and source content, matching the
repository's mandatory project layout.

