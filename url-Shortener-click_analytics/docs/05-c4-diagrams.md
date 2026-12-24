# Phase 0: C4 Diagrams

These Mermaid C4 diagrams show logical boundaries. Deployment specifics and unavoidable consistency limitations are
in the [design](./02-design-document.md) and [architecture diagrams](./03-architecture-diagrams.md).

## Decision: problem / alternatives / chosen approach

- **Problem:** A single service diagram obscures tenant authorization, cache-hit analytics and deployment boundaries.
- **Alternatives:** One undifferentiated component or a separate service per small feature.
- **Chosen approach:** Model distinct frontend, management, redirect, edge and analytics containers, with
  feature-layered components inside the control plane.

## Level 1: System context

```mermaid
C4Context
    title Level 1 - System context
    Person(tenant, "Tenant user", "Manages links and reviews tenant analytics")
    Person(visitor, "End user", "Opens a short URL")
    System(shortener, "Multi-tenant URL shortener", "Manages links, redirects visitors and reports click analytics")
    System_Ext(identity, "Identity provider", "Authenticates tenant users")
    System_Ext(destination, "Destination website", "Receives visitors after a redirect")
    Rel(tenant, shortener, "Manages links and views analytics", "HTTPS")
    Rel(shortener, identity, "Validates identity tokens", "OIDC")
    Rel(visitor, shortener, "Opens short URL", "HTTPS")
    Rel(shortener, visitor, "Returns redirect with destination", "HTTP 301 or 302")
    Rel(visitor, destination, "Follows redirect", "HTTPS or HTTP")
```

## Level 2: Container diagram

```mermaid
C4Container
    title Level 2 - Containers and backing services
    Person(tenant, "Tenant user", "Manages links and analytics")
    Person(visitor, "End user", "Opens short URLs")
    System_Ext(identity, "Identity provider", "OIDC")
    System_Ext(destination, "Destination website", "External target")
    System_Boundary(system, "URL shortener system") {
        Container(ui, "React dashboard", "React, Vite, Tailwind", "Link management and analytics")
        Container(api, "Control plane API", "Spring Boot", "Tenant-authorized link and analytics APIs")
        Container(worker, "Outbox worker", "Spring Boot worker", "Projects versions and requests invalidation")
        Container(edge, "Edge cache", "Nginx or CloudFront", "Caches and serves public redirects; logs viewer requests")
        Container(redirect, "Redirect service", "Spring Boot", "Looks up code and enforces status and expiration")
        Container(collector, "Log delivery and queue", "Local collector or S3 and SQS", "Delivers viewer logs asynchronously")
        Container(normalizer, "Click normalizer", "Lambda", "Validates and normalizes delivered click logs")
        Container(aggregator, "Aggregate worker", "Worker", "Deduplicates and aggregates normalized events")
        ContainerDb(pg, "Relational database", "PostgreSQL or RDS", "Tenants, links, outbox and aggregates")
        ContainerDb(ddb, "Projection store", "DynamoDB", "Versioned short-code records")
        ContainerDb(s3, "Log and event storage", "S3", "Restricted raw landing and normalized archive")
    }
    Rel(tenant, ui, "Uses", "HTTPS")
    Rel(ui, api, "Calls tenant-scoped endpoints", "HTTPS and JSON")
    Rel(api, identity, "Validates bearer tokens", "OIDC")
    Rel(api, pg, "Reads and writes", "SQL")
    Rel(worker, pg, "Claims outbox rows", "SQL")
    Rel(worker, ddb, "Writes versioned projection", "AWS API")
    Rel(worker, edge, "Requests invalidation where supported")
    Rel(visitor, edge, "Opens short URL", "HTTPS")
    Rel(edge, redirect, "Requests on cache miss", "HTTP or HTTPS")
    Rel(redirect, ddb, "Reads code", "AWS API")
    Rel(edge, collector, "Delivers viewer logs asynchronously")
    Rel(collector, s3, "Stages restricted logs")
    Rel(collector, normalizer, "Triggers batch processing")
    Rel(normalizer, ddb, "Resolves code ownership")
    Rel(normalizer, s3, "Writes normalized archive")
    Rel(s3, aggregator, "Notifies archive availability")
    Rel(aggregator, pg, "Deduplicates and writes aggregates", "SQL")
    Rel(api, s3, "Reads bounded normalized events")
    Rel(visitor, destination, "Follows redirect", "HTTP or HTTPS")
```

The local collector and AWS log-delivery queue use different mechanics; the diagram is logical, not a claim that
CloudFront writes directly to Lambda. The external destination is contacted by the visitor, not the backend.

## Level 3: Component diagram

```mermaid
C4Component
    title Level 3 - Frontend, control plane, data plane and analytics
    Person(tenant, "Tenant user")
    Person(visitor, "End user")
    Container_Boundary(frontend, "React dashboard") {
        Component(shell, "Identity and tenant shell", "React", "Tenant context and authentication")
        Component(linksUI, "Link management", "React", "Link list, form and expiry controls")
        Component(charts, "Analytics dashboard", "React and Recharts", "Filters, charts, tables and freshness")
        Component(client, "Typed API client", "TypeScript", "Tenant-scoped API requests")
    }
    Container_Boundary(control, "Control plane API") {
        Component(auth, "Authentication and authorization", "Security", "Verify OIDC and tenant membership")
        Component(linkController, "Link controller", "controller", "Validate request DTOs")
        Component(linkService, "Link service", "service", "Link rules and transactional outbox")
        Component(linkRepo, "Link and outbox repositories", "repository", "Tenant-scoped persistence")
        Component(analyticsController, "Analytics controller", "controller", "Validate filters and return DTOs")
        Component(analyticsService, "Analytics service", "service", "Tenant-scoped queries and freshness")
        Component(analyticsRepo, "Analytics repositories", "repository", "Aggregate and bounded archive reads")
    }
    Container_Boundary(projection, "Outbox worker") {
        Component(sync, "Projection publisher", "worker", "Lease, version-fence, retry and invalidate")
    }
    Container_Boundary(data, "Data plane") {
        Component(edge, "Edge cache", "Nginx or CloudFront", "Serve cached redirects and emit viewer logs")
        Component(redirectController, "Redirect controller", "controller", "GET and HEAD handling")
        Component(redirectService, "Redirect service", "service", "Status, expiry and cache policy")
        Component(redirectRepo, "Projection repository", "repository", "Read by globally unique code")
        Component(emitter, "Diagnostic emitter", "async", "Non-blocking origin telemetry; not click counts")
    }
    Container_Boundary(pipeline, "Analytics pipeline") {
        Component(delivery, "Viewer log delivery", "Collector or S3 and SQS", "Async best-effort delivery")
        Component(normalizer, "Normalizer", "Lambda", "Tenant resolution, validation and privacy filtering")
        Component(aggregate, "Aggregator", "worker", "Event deduplication and aggregate updates")
    }
    ContainerDb(pg, "PostgreSQL", "Database", "Authoritative links, outbox and aggregates")
    ContainerDb(ddb, "DynamoDB", "Database", "Versioned code projection")
    ContainerDb(s3, "S3", "Object store", "Restricted landing and normalized archive")
    Rel(tenant, shell, "Uses")
    Rel(shell, linksUI, "Provides tenant context")
    Rel(shell, charts, "Provides tenant context")
    Rel(linksUI, client, "Calls")
    Rel(charts, client, "Calls")
    Rel(client, auth, "Sends bearer token and tenant context")
    Rel(auth, linkController, "Authorizes")
    Rel(auth, analyticsController, "Authorizes")
    Rel(linkController, linkService, "Calls")
    Rel(linkService, linkRepo, "Calls")
    Rel(linkRepo, pg, "Commits link and outbox")
    Rel(analyticsController, analyticsService, "Calls")
    Rel(analyticsService, analyticsRepo, "Calls")
    Rel(analyticsRepo, pg, "Queries tenant aggregates")
    Rel(analyticsRepo, s3, "Reads bounded normalized events")
    Rel(sync, pg, "Claims outbox")
    Rel(sync, ddb, "Projects versions")
    Rel(sync, edge, "Requests invalidation where supported")
    Rel(visitor, edge, "Requests short URL")
    Rel(edge, redirectController, "Forwards cache miss")
    Rel(redirectController, redirectService, "Calls")
    Rel(redirectService, redirectRepo, "Calls")
    Rel(redirectRepo, ddb, "Reads projection")
    Rel(redirectService, emitter, "Publishes optional diagnostic")
    Rel(edge, delivery, "Emits viewer access log")
    Rel(delivery, s3, "Stages logs")
    Rel(delivery, normalizer, "Notifies")
    Rel(normalizer, ddb, "Resolves link ownership")
    Rel(normalizer, s3, "Archives normalized events")
    Rel(s3, aggregate, "Triggers processing")
    Rel(aggregate, pg, "Deduplicates and updates aggregates")
```

DTOs and domain models are data types within their feature boundaries rather than independently deployed components.
Repository access remains behind service interfaces; neither controller accesses a repository directly.
