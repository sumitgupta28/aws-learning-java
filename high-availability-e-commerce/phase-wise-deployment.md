# High-Availability E-Commerce Phase-Wise Deployment

This document explains the delivery order from local development to a production-style AWS deployment. Each phase has
an explicit verification gate before the next phase starts.

## Delivery overview

```mermaid
flowchart LR
    P1["Phase 1<br/>Floci control plane"] --> P2["Phase 2<br/>Backend and data model"]
    P2 --> P3["Phase 3<br/>Terraform platform"]
    P3 --> P4["Phase 4<br/>Floci ECS deployment"]
    P4 --> P5["Phase 5<br/>Operations and private tooling"]
    P5 --> P6["Phase 6<br/>AWS production environment"]
    P6 --> P7["Phase 7<br/>Authentication and React UI"]
    P7 --> P8["Phase 8<br/>Service extraction"]
```

## Phase 1 — Floci control plane

**Goal:** Start one repeatable local AWS-compatible control plane.

```mermaid
flowchart LR
    Host["Developer host"] -->|"localhost:4566"| Floci["hae-floci"]
    Floci <-->|"Docker socket"| Engine["Docker Engine"]
    Floci --> Volume[("hae-floci-data")]
    Floci --> Network["hae-net"]
```

Deploy:

```bash
docker compose up -d floci
```

Exit gate:

- `hae-floci` is healthy.
- Port `4566` is available.
- Floci can launch ECS and RDS sibling containers on `hae-net`.

## Phase 2 — Backend and data model

**Goal:** Complete application behavior before infrastructure complexity.

```mermaid
flowchart LR
    API["Spring Boot modular monolith"]
    API --> Product
    API --> Inventory
    API --> Cart
    API --> Order
    Product --> RDS[(RDS PostgreSQL)]
    Inventory --> RDS
    Order --> RDS
    Cart --> DDB[(DynamoDB)]
    Order --> Idempotency[(DynamoDB idempotency)]
```

Implemented:

- Product catalog
- Independent Inventory stock aggregate
- DynamoDB shopping carts
- Transactional orders
- Idempotency claims
- Flyway schema through version 3
- ArchUnit feature-boundary tests

Exit gate:

```bash
cd e-commerce-backend
./gradlew clean test bootJar
```

## Phase 3 — Terraform platform

**Goal:** Create the local AWS-style platform through Terraform.

```mermaid
flowchart TB
    subgraph VPC["hae-vpc 10.42.0.0/16"]
        SubnetA["Application subnet<br/>10.42.10.0/24<br/>us-east-1a"]
        SubnetB["Application subnet<br/>10.42.11.0/24<br/>us-east-1b"]
        AppSG["Application security group<br/>TCP 8099 from VPC"]
        ToolSG["Tooling security group<br/>zero ingress"]
    end

    IAM["ECS execution and task IAM roles"]
    Logs["CloudWatch log group"]
    RDS["Floci RDS PostgreSQL"]
    DDB["DynamoDB carts and idempotency"]
    ECR["ECR repository"]

    Terraform --> VPC
    Terraform --> IAM
    Terraform --> Logs
    Terraform --> RDS
    Terraform --> DDB
    Terraform --> ECR
```

Deploy:

```bash
cd e-commerce-infra/terraform/local
terraform init
terraform validate
terraform apply
```

Exit gate:

- VPC, two subnets, security groups, IAM roles, RDS, DynamoDB, ECR, and CloudWatch exist in Floci.
- `terraform apply` completes without unsupported-service fallbacks.

## Phase 4 — Floci ECS deployment

**Goal:** Replace direct application startup with an ECS-managed workload.

```mermaid
sequenceDiagram
    participant Dev as Developer
    participant TF as Terraform
    participant Floci as Floci ECS API
    participant Task as ECS/Fargate task
    participant RDS as Floci RDS
    participant DDB as Floci DynamoDB

    Dev->>Dev: Build hae/order-service:local
    Dev->>TF: terraform apply
    TF->>Floci: Register task definition
    TF->>Floci: Create/update ECS service
    Floci->>Task: Launch Docker workload on hae-net
    Task->>RDS: Flyway + PostgreSQL traffic
    Task->>DDB: Cart + idempotency traffic
    Task->>Floci: CloudWatch log delivery
```

Local image deployment:

```bash
cd e-commerce-backend
docker build -t hae/order-service:local .

cd ../e-commerce-infra/terraform/local
terraform apply
```

The local task uses the preloaded `hae/order-service:local` image. Floci also creates an ECR repository for the later
registry-based workflow. AWS deployments will use ECR instead of relying on a preloaded Docker image.

Exit gate:

```bash
cd e-commerce-infra
./scripts/smoke-test.sh
./scripts/test-ecs-replacement.sh
```

- ECS reaches the desired running count.
- RDS and DynamoDB application flows succeed.
- Logs appear in CloudWatch.
- Stopping a task causes ECS to launch a replacement.

## Phase 5 — Operations, private tooling, and DNS

**Goal:** Validate zero-SSH operations and private discovery.

```mermaid
flowchart LR
    Operator["Operator"] -->|"AWS SSM command"| SSM["Floci SSM"]
    SSM --> Tooling["Private EC2 tooling workload<br/>zero ingress"]
    Tooling --> RDS["RDS proxy"]

    Resolver["Private DNS client"] --> Route53["hae.internal hosted zone"]
    Route53 --> ToolRecord["tooling.hae.internal"]
    Route53 --> OrderRecord["orders.hae.internal"]
```

Implemented:

- Private EC2 tooling workload
- IAM instance profile and SSM permissions
- Zero-ingress tooling security group
- SSM `AWS-RunShellScript` command execution
- Private Route 53 zone and records

Floci supports SSM command execution for this workload, but does not populate `DescribeInstanceInformation`; smoke
tests therefore verify successful command execution rather than managed-instance inventory.

## Phase 6 — Real AWS production environment

**Goal:** Promote the validated design to AWS with managed durability and high availability.

```mermaid
flowchart TB
    DNS["Route 53 + HTTPS"] --> ALB["Application Load Balancer<br/>public subnets"]
    ALB --> ECSA["ECS task<br/>Availability Zone A"]
    ALB --> ECSB["ECS task<br/>Availability Zone B"]
    ECSA --> RDS[("RDS PostgreSQL<br/>Multi-AZ")]
    ECSB --> RDS
    ECSA --> DDB[(DynamoDB)]
    ECSB --> DDB
    ECSA --> CW["CloudWatch"]
    ECSB --> CW
    SSM["SSM Session Manager"] --> Tool["Private EC2 tooling"]
    Tool --> RDS
```

Required changes:

- Use ECR images
- Create public/private/isolated subnets and route tables
- Enable RDS Multi-AZ and Secrets Manager
- Add ALB, ACM, HTTPS, Route 53 alias, WAF as needed
- Add NAT/VPC endpoint cost controls
- Add ECS autoscaling, deployment rollback, alarms, and SNS
- Run Multi-AZ failover and replacement exercises

## Phase 7 — Authentication and React UI

**Goal:** Add explicit `SHOPPER` and `ADMIN` experiences after backend authorization is stable.

```mermaid
flowchart LR
    Shopper["SHOPPER"] --> UI["React + Tailwind"]
    Admin["ADMIN"] --> UI
    UI --> Auth["Identity provider / JWT boundary"]
    UI --> Gateway["Protected backend APIs"]
    Gateway --> Product
    Gateway --> Inventory
    Gateway --> Cart
    Gateway --> Order
```

Backend authorization must be complete before privileged UI routes are enabled. Shopper users access only their own
carts and orders. Admin users manage products, inventory, and order administration.

## Phase 8 — Gradle modules and optional service extraction

**Goal:** Extract features only when operational boundaries justify the complexity.

```mermaid
flowchart LR
    App["Application module"] --> ProductModule["Product module"]
    App --> InventoryModule["Inventory module"]
    App --> CartModule["Cart module"]
    App --> OrderModule["Order module"]
    ProductModule --> Contracts["Shared contracts"]
    InventoryModule --> Contracts
    CartModule --> Contracts
    OrderModule --> Contracts
```

First split:

1. Product
2. Inventory
3. Cart
4. Order
5. Shared contracts/application shell

Only after module extraction should a feature move to a separate service. A split requires replacing shared
transactions with reservation, release, idempotency, and compensation workflows.

## Current milestone status

Phases 1 through 5 are implemented and verified locally with Floci. Phase 6 is the next planned infrastructure
milestone. Phases 7 and 8 must follow authentication, operational validation, and real-AWS deployment.

