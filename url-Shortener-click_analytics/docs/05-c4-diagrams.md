# Phase 0: C4 Diagrams

These proposed logical views use standard Mermaid flowcharts for GitHub Markdown. See the
[design](./02-design-document.md) and [local/AWS architecture](./03-architecture-diagrams.md) for deployment details
and limitations.

## Level 1: System context

```mermaid
flowchart TB
    tenant(["Tenant user<br/>[Person]<br/>Manages links and views analytics"])
    visitor(["End user<br/>[Person]<br/>Opens short URLs"])
    identity["Identity provider<br/>[External system / OIDC]<br/>Authenticates tenant users"]
    destination["Destination website<br/>[External system]<br/>Receives redirected visitors"]

    subgraph sys["Multi-Tenant URL Shortener [Software System]"]
        shortener["URL shortener and analytics<br/>[Software system]<br/>Manages links and redirects"]
    end

    tenant -->|"Manages links [HTTPS]"| shortener
    visitor -->|"Requests short URLs [HTTPS]"| shortener
    shortener -->|"Returns redirect [HTTP]"| visitor
    shortener -->|"Verifies identity [OIDC]"| identity
    shortener -->|"References target [URL]"| destination
    visitor -->|"Follows redirect [HTTP]"| destination

    classDef person fill:#08427b,stroke:#052e56,color:#ffffff;
    classDef system fill:#1168bd,stroke:#0b4884,color:#ffffff;
    classDef external fill:#666666,stroke:#444444,color:#ffffff;
    classDef datastore fill:#30475e,stroke:#1d2c3b,color:#ffffff;
    class tenant,visitor person;
    class shortener system;
    class identity,destination external;
```

The destination is contacted by the visitor, not by the backend.

## Level 2: Container diagram

```mermaid
flowchart TB
    tenant(["Tenant user<br/>[Person]<br/>Manages links and analytics"])
    visitor(["End user<br/>[Person]<br/>Opens short URLs"])
    identity["Identity provider<br/>[External system / OIDC]<br/>Authenticates tenant users"]
    destination["Destination website<br/>[External system]<br/>Receives redirected visitors"]

    subgraph sys["Multi-Tenant URL Shortener [Software System]"]
        ui["React dashboard<br/>[React, Vite, Tailwind]<br/>Manages links and analytics"]
        api["Control plane API<br/>[Spring Boot, Java 21+]<br/>Serves tenant-scoped APIs"]
        worker["Outbox worker<br/>[Worker]<br/>Projects link changes"]
        edge["Edge cache<br/>[Nginx / CloudFront]<br/>Caches and logs redirects"]
        redirect["Redirect service<br/>[Spring Boot, Java 21+]<br/>Resolves active short codes"]
        delivery["Log delivery and queue<br/>[Collector / S3 / SQS]<br/>Delivers viewer logs"]
        normalizer["Click normalizer<br/>[Lambda]<br/>Normalizes delivered logs"]
        aggregator["Aggregate worker<br/>[Worker]<br/>Deduplicates and aggregates events"]
        pg[("Relational database<br/>[PostgreSQL / RDS]<br/>Stores links and aggregates")]
        ddb[("Projection store<br/>[DynamoDB]<br/>Stores versioned code mappings")]
        s3[("Log and event storage<br/>[S3]<br/>Stores logs and click archives")]
    end

    tenant -->|"Uses dashboard [HTTPS]"| ui
    ui -->|"Calls tenant APIs [HTTPS]"| api
    api -->|"Verifies tokens [OIDC]"| identity
    api -->|"Reads and writes [SQL]"| pg
    api -->|"Reads bounded events [S3]"| s3
    worker -->|"Claims outbox rows [SQL]"| pg
    worker -->|"Projects link versions [API]"| ddb
    worker -->|"Requests cache invalidation"| edge
    visitor -->|"Opens short URL [HTTPS]"| edge
    edge -->|"Forwards cache miss [HTTP]"| redirect
    redirect -->|"Looks up code [API]"| ddb
    edge -->|"Emits viewer access logs"| delivery
    delivery -->|"Stages restricted logs [S3]"| s3
    delivery -->|"Notifies batch normalizer"| normalizer
    normalizer -->|"Resolves code ownership [API]"| ddb
    normalizer -->|"Reads and archives events [S3]"| s3
    s3 -->|"Notifies archive availability"| aggregator
    aggregator -->|"Reads normalized events [S3]"| s3
    aggregator -->|"Writes deduplicated aggregates [SQL]"| pg
    visitor -->|"Follows redirect [HTTP]"| destination

    classDef person fill:#08427b,stroke:#052e56,color:#ffffff;
    classDef system fill:#1168bd,stroke:#0b4884,color:#ffffff;
    classDef external fill:#666666,stroke:#444444,color:#ffffff;
    classDef datastore fill:#30475e,stroke:#1d2c3b,color:#ffffff;
    class tenant,visitor person;
    class ui,api,worker,edge,redirect,delivery,normalizer,aggregator system;
    class identity,destination external;
    class pg,ddb,s3 datastore;
```

The local collector and AWS log-delivery queue use different mechanics; the diagram is logical, not a claim that
CloudFront writes directly to Lambda.

## Level 3: Component diagrams

The component view is split across focused diagrams to keep relationships readable. Shared elements appear in more
than one view.

### Dashboard and control plane

```mermaid
flowchart TB
    tenant(["Tenant user<br/>[Person]<br/>Manages links and analytics"])
    identity["Identity provider<br/>[External system / OIDC]<br/>Authenticates tenant users"]
    pg[("PostgreSQL<br/>[Database]<br/>Stores links and aggregates")]
    s3[("S3<br/>[Object storage]<br/>Stores normalized events")]

    subgraph frontend["React Dashboard [Container]"]
        shell["Identity and tenant shell<br/>[React component]<br/>Provides authenticated context"]
        linksUi["Link management<br/>[React component]<br/>Manages link lifecycle"]
        charts["Analytics dashboard<br/>[React / Recharts]<br/>Shows charts and freshness"]
        client["Typed API client<br/>[TypeScript]<br/>Calls tenant-scoped APIs"]
    end

    subgraph control["Control Plane API [Container]"]
        auth["Authentication and authorization<br/>[Security]<br/>Verifies identity and membership"]
        linkController["Link controller<br/>[Controller]<br/>Validates link requests"]
        linkService["Link service<br/>[Service]<br/>Enforces link rules"]
        linkRepo["Link and outbox repositories<br/>[Repository]<br/>Persist links and outbox"]
        analyticsController["Analytics controller<br/>[Controller]<br/>Validates analytics filters"]
        analyticsService["Analytics service<br/>[Service]<br/>Scopes analytics and freshness"]
        analyticsRepo["Analytics repositories<br/>[Repository]<br/>Read aggregates and events"]
    end

    tenant -->|"Signs in and selects tenant"| shell
    shell -->|"Provides tenant context"| linksUi
    shell -->|"Provides tenant context"| charts
    linksUi -->|"Requests link operations"| client
    charts -->|"Requests filtered analytics"| client
    client -->|"Sends token and tenant"| auth
    auth -->|"Verifies tokens [OIDC]"| identity
    auth -->|"Checks tenant membership [SQL]"| pg
    auth -->|"Authorizes link requests"| linkController
    auth -->|"Authorizes analytics requests"| analyticsController
    linkController -->|"Invokes link use cases"| linkService
    linkService -->|"Commits transactional changes"| linkRepo
    linkRepo -->|"Stores links and outbox [SQL]"| pg
    analyticsController -->|"Requests analytics queries"| analyticsService
    analyticsService -->|"Requests tenant-scoped data"| analyticsRepo
    analyticsRepo -->|"Reads aggregates and freshness [SQL]"| pg
    analyticsRepo -->|"Reads bounded tenant events [S3]"| s3

    classDef person fill:#08427b,stroke:#052e56,color:#ffffff;
    classDef system fill:#1168bd,stroke:#0b4884,color:#ffffff;
    classDef external fill:#666666,stroke:#444444,color:#ffffff;
    classDef datastore fill:#30475e,stroke:#1d2c3b,color:#ffffff;
    class tenant person;
    class shell,linksUi,charts,client,auth,linkController,linkService,linkRepo,analyticsController,analyticsService,analyticsRepo system;
    class identity external;
    class pg,s3 datastore;
```

### Outbox and redirect data plane

```mermaid
flowchart TB
    visitor(["End user<br/>[Person]<br/>Opens short URLs"])
    pg[("PostgreSQL<br/>[Database]<br/>Stores links and outbox")]
    ddb[("DynamoDB<br/>[NoSQL]<br/>Stores versioned projections")]

    subgraph projection["Outbox Worker [Container]"]
        sync["Projection publisher<br/>[Worker component]<br/>Retries versioned projections"]
    end

    subgraph data["Redirect Data Plane [Containers]"]
        edge["Edge cache<br/>[Nginx / CloudFront]<br/>Caches redirects and logs viewers"]
        redirectController["Redirect controller<br/>[Controller]<br/>Handles GET and HEAD"]
        redirectService["Redirect service<br/>[Service]<br/>Enforces status and expiry"]
        redirectRepo["Projection repository<br/>[Repository]<br/>Looks up short codes"]
        emitter["Diagnostic emitter<br/>[Async component]<br/>Publishes origin telemetry"]
    end

    sync -->|"Claims outbox records [SQL]"| pg
    sync -->|"Projects link versions [API]"| ddb
    sync -->|"Requests cache invalidation"| edge
    visitor -->|"Requests short URL [HTTPS]"| edge
    edge -->|"Forwards cache miss [HTTP]"| redirectController
    redirectController -->|"Requests redirect resolution"| redirectService
    redirectService -->|"Looks up short code"| redirectRepo
    redirectRepo -->|"Reads projection [API]"| ddb
    redirectService -->|"Emits optional origin diagnostics"| emitter

    classDef person fill:#08427b,stroke:#052e56,color:#ffffff;
    classDef system fill:#1168bd,stroke:#0b4884,color:#ffffff;
    classDef external fill:#666666,stroke:#444444,color:#ffffff;
    classDef datastore fill:#30475e,stroke:#1d2c3b,color:#ffffff;
    class visitor person;
    class sync,edge,redirectController,redirectService,redirectRepo,emitter system;
    class pg,ddb datastore;
```

### Analytics pipeline

```mermaid
flowchart TB
    edge["Edge cache<br/>[Nginx / CloudFront]<br/>Records viewer requests"]
    ddb[("DynamoDB<br/>[NoSQL]<br/>Stores code ownership")]
    s3[("S3<br/>[Object storage]<br/>Stores logs and archives")]
    pg[("PostgreSQL<br/>[Database]<br/>Stores deduplicated aggregates")]

    subgraph pipeline["Analytics Pipeline [Containers]"]
        delivery["Viewer log delivery<br/>[Collector / S3 / SQS]<br/>Delivers logs asynchronously"]
        normalizer["Normalizer<br/>[Lambda]<br/>Validates and normalizes logs"]
        aggregate["Aggregator<br/>[Worker]<br/>Deduplicates and updates counts"]
    end

    edge -->|"Emits viewer access logs"| delivery
    delivery -->|"Stages restricted logs [S3]"| s3
    delivery -->|"Notifies batch normalizer"| normalizer
    normalizer -->|"Resolves code ownership [API]"| ddb
    normalizer -->|"Reads and archives events [S3]"| s3
    s3 -->|"Notifies archive availability"| aggregate
    aggregate -->|"Reads normalized events [S3]"| s3
    aggregate -->|"Updates deduplicated aggregates [SQL]"| pg

    classDef person fill:#08427b,stroke:#052e56,color:#ffffff;
    classDef system fill:#1168bd,stroke:#0b4884,color:#ffffff;
    classDef external fill:#666666,stroke:#444444,color:#ffffff;
    classDef datastore fill:#30475e,stroke:#1d2c3b,color:#ffffff;
    class edge,delivery,normalizer,aggregate system;
    class ddb,s3,pg datastore;
```

Viewer logs, including edge hits, feed the analytics pipeline asynchronously; diagnostic origin events do not count as
clicks. Log delivery is best-effort and may be delayed. Controllers do not access repositories directly.

## Level 4: Code

No Level 4 code diagram was present in the existing Phase 0 model; application code has not been implemented.
