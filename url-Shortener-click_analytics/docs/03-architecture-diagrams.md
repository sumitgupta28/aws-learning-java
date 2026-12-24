# Phase 0: Architecture Diagrams

These are proposed target-state diagrams. Solid flows are required; dashed flows represent telemetry, emulation, or
optional multi-region capability. Neither target has been deployed or verified.

## Decision: problem / alternatives / chosen approach

- **Problem:** A local learning environment needs a comparable application architecture without pretending to
  reproduce AWS networking, edge, IAM or managed-service behavior.
- **Alternatives:** Separate unrelated implementations for local and AWS, or assume Floci is identical to AWS.
- **Chosen approach:** Share application contracts and portable Terraform modules; explicitly adapt unsupported
  infrastructure and verify emulator capabilities in Phase 1.

## Local: Docker Compose and Floci

```mermaid
flowchart LR
    Tenant[Tenant browser] --> UI[React dashboard]
    UI --> CP[Control plane API]
    User[End user] --> Edge[Nginx edge cache]
    Edge -->|cache miss| Redirect[Redirect service]
    CP --> PG[(PostgreSQL)]
    PG --> Outbox[Outbox worker]
    Outbox --> DDB[(Floci DynamoDB)]
    Outbox -. cache invalidation or TTL .-> Edge
    Redirect --> DDB
    Edge -. viewer access logs .-> Collector[Local log collector]
    Collector --> Landing[(Floci S3 log landing)]
    Landing --> Queue[Floci SQS or local adapter]
    Queue --> Lambda[Floci normalizer Lambda or local adapter]
    Lambda --> DDB
    Lambda --> Archive[(Floci S3 normalized archive)]
    Archive --> Agg[Aggregate worker]
    Agg --> PG
    CP --> Archive
    Infra[Terraform local-floci] -. provisions supported APIs .-> Floci[Floci services]
    Floci -. emulates .-> DDB
    Floci -. emulates .-> Landing
    Floci -. emulates .-> Queue
    Floci -. emulates .-> Lambda
    Floci -. IAM and CloudWatch stubs .-> Obs[Structured JSON logs and local metrics]
    CP -. logs .-> Obs
    Redirect -. logs .-> Obs
```

`CP -> Archive` is a bounded, server-side, tenant-filtered raw-event read, never a browser-to-shared-bucket link.
Local adapters are explicit fallbacks only if the corresponding Floci integration cannot be demonstrated. Stock Nginx
does not imply a cache-purge API; implement a supported local invalidation mechanism or rely on the documented TTL.
The development identity mechanism and service ports are not yet selected.

## AWS: production target

```mermaid
flowchart LR
    Tenant[Tenant browser] --> UI[React dashboard hosting]
    UI --> ALB[Public ALB HTTPS]
    ALB --> CP[Control plane ECS private subnets]
    CP --> RDS[(RDS PostgreSQL private subnets)]
    RDS --> Outbox[Outbox worker ECS]
    Outbox --> DDB[(DynamoDB projection)]
    Outbox -. path invalidation .-> CF[CloudFront redirect cache]
    User[End user] --> DNS[Route 53]
    DNS --> CF
    CF -->|miss| RedirectALB[Redirect origin ALB]
    RedirectALB --> Redirect[Redirect ECS private subnets]
    Redirect --> DDB
    CF -. viewer access logs .-> Landing[(S3 restricted log landing)]
    Landing --> Queue[SQS notifications and DLQ]
    Queue --> Lambda[Normalizer Lambda]
    Lambda --> DDB
    Lambda --> Archive[(S3 normalized archive)]
    Archive --> AggQueue[SQS notifications and DLQ]
    AggQueue --> Agg[Aggregate worker]
    Agg --> RDS
    CP --> Archive
    IAM[IAM roles and policies] -. least privilege .-> CP
    IAM -. least privilege .-> Redirect
    IAM -. least privilege .-> Lambda
    CP -. logs and metrics .-> CW[CloudWatch dashboards and alarms]
    Redirect -. logs and metrics .-> CW
    Lambda -. logs and metrics .-> CW
    DNS -. health check and failover .-> Secondary[Optional separately provisioned secondary region]
```

All viewer redirects, including cache hits, are counted from edge logs once delivered and processed; origin telemetry
is diagnostic only. The API and UI hosting may use their own hostnames. The secondary region requires independently
deployed resources, replicated projection, data recovery, single-writer fencing and tested promotion. DNS failover
alone is not regional disaster recovery.

## Component mapping

| Concern | Local | AWS | Material difference |
|---|---|---|---|
| Dashboard | React dev server or container | React static hosting and HTTPS delivery | Development hosting is not production hosting. |
| Management | Spring Boot + PostgreSQL | ECS + RDS in private subnets | Managed HA/networking are AWS-only. |
| Public routing | Nginx | Route 53 + CloudFront + ALB | Local cache is an approximation, not a CloudFront implementation. |
| Redirect lookup | Spring Boot + Floci DynamoDB | ECS + DynamoDB | Same key contract; latency/availability differ. |
| Async pipeline | Local collector, Floci S3/SQS/Lambda or documented adapters | CloudFront log delivery, S3, SQS and Lambda | Log fields, trigger support and delivery timing differ. |
| Metrics and identity | Local logs and explicitly gated development auth | CloudWatch, IAM and verified OIDC | Local stubs do not prove policy enforcement. |

Refer to [design](./02-design-document.md) for consistency, privacy, cache and failover limitations.
