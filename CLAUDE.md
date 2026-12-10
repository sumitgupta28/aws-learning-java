# CLAUDE.md

This file provides guidance to Claude Code (claude.ai/code) when working with code in this repository.

## Repository shape

A collection of **independent** AWS learning demos. There is no root build: each top-level folder is a self-contained
project with its own Gradle wrapper, frontend, README and (where needed) Terraform. Always `cd` into the module before
running Gradle/npm/Terraform.

| Folder | Backend dir | Build | Ports (backend / UI) | External services |
|---|---|---|---|---|
| `file-upload-demo/` | `file-upload-demo/file-upload-demo/` (README says `backend/`, but the folder is `file-upload-demo/`) | Gradle **Kotlin DSL**, plain AWS SDK v2 BOM | 8080 / 5173 | AWS S3 via Floci |
| `outbox-pattern-table/` | `order-service/` | Gradle **Groovy**, Spring Cloud AWS 3.4 BOM | 8090 / 5174 | DynamoDB, SQS via Floci |
| `outbox-pattern-cdc/` | `order-service-cdc/` | Gradle **Groovy**, Spring Cloud AWS 3.4 BOM | 8091 / 5175 | DynamoDB Streams, EventBridge Pipes, SQS, IAM via Floci |
| `aws-sqs-sns/` | `registration-service/`, `notification-worker/` (Gradle **multi-project** root is `aws-sqs-sns/`) | Gradle **Groovy**, plain AWS SDK v2 BOM, JPA + Flyway + Postgres | 8092, 8093 / 5176 (containers 8080, 8081 / 80) | SQS, SNS, Floci, Postgres, ECS/ALB/ECR/RDS via Terraform |
| `rest-grpc-communication/` | `order-service/`, `payment-service/`, `proto-contracts/` (Gradle **multi-project** root is `rest-grpc-communication/`) | Gradle **Groovy**, `net.devh` gRPC starter, protobuf Gradle plugin, JPA + Flyway + Postgres | 8094 (container 8080) + payment gRPC 9090 / actuator 8082 / 5177; own Postgres on host 5433 | Postgres; optional Helm/Kubernetes |
| `spring-redis-sentinel/` | root Spring Boot app | Gradle **Groovy**, Spring Data Redis / Lettuce | 8095 / none | Redis master, two replicas, three Sentinels |
| `spring-temporal/` | root Spring Boot app | Gradle **Groovy**, plain Temporal Java SDK 1.22.2 | 9191 / Swagger UI 9191; Temporal Web UI 8089 | Temporal server and Postgres |
| `spring-cloud-gateway-rate-limiter/` | module root | Docker Compose Redis primary/replica/Insight + two Spring services | 8080, 8097, 6379, 6380, 5540 | Redis primary/replica |
| `spring-cloud-gateway-rate-limiter/rate-limiter-backend/` | root Spring Boot gateway app | Gradle **Groovy**, Spring Cloud Gateway + Reactive Redis | 8080 / Redis Insight 5540 in Helm | Redis primary/replica and order-service |
| `spring-cloud-gateway-rate-limiter/order-service/` | root Spring Boot app | Gradle **Groovy**, Spring Web MVC + Actuator | 8097 / none | Standalone downstream REST service |
| `aws-cdn-demo/` | `backend/` | Gradle **Groovy**, Spring Boot 3.5, AWS SDK v2 S3/S3Presigner + one React/Vite app | 8080 / 5173 (`/uploader`, `/consumer`) | Floci S3 on 4566 + local CDN proxy on 4567 |
| `geopulse-dispatch/` | `geopulse-dispatch-backend/` | Gradle **Groovy**, Spring Boot 3.5, PostgreSQL/PostGIS/pgvector + React/Vite | 8098 / 5175 | PostgreSQL 16, PostGIS, pgvector |
| `spring-boot-websocket/` | root Spring Boot app | Gradle **Groovy**, STOMP/SockJS WebSocket + React/Vite | 8096 / 5178 | None; in-memory demo |

Shared backend stack: Java 21 (Gradle toolchain), Spring Boot 3.5, and Lombok + `@Slf4j` unless noted otherwise.
Frontend demos use React 19 + TypeScript + Vite + axios and Vitest. New demos take the next free backend/UI port pair and
must not collide on AWS or Docker/Kubernetes resource names. The CDC demo prefixes AWS resources with `cdc_` / `cdc-`
because all AWS demos share one Floci instance. Redis and Temporal demos do not use AWS/Floci.

## Local AWS: Floci

All demos target **Floci**, a local AWS emulator, at `http://localhost:4566` with credentials `test`/`test`, region
`us-east-1`:

```bash
docker run -d --name floci -p 4566:4566 floci/floci:latest
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_REGION=us-east-1
aws --endpoint-url http://localhost:4566 <service> <command>
```

`aws-sqs-sns` is the exception: its `docker-compose.yml` starts its **own** Floci (and Postgres 16) on 4566, so stop
the shared `floci` container first. Its Terraform (`infra/terraform`, local state) runs against Floci by default
(`use_local_endpoint = true`, ECS services with 0 tasks, no RDS) and against AWS with `use_local_endpoint = false`.

Floci is in-memory by default. After a Floci restart, `outbox-pattern-table` Terraform local state is stale; recreate with
`rm -f terraform.tfstate terraform.tfstate.backup && terraform apply`.

`outbox-pattern-cdc` keeps Terraform state **in Floci S3** (bucket `tfstate-outbox-cdc`, created by
`ci/bootstrap-state.sh`) and needs `-backend-config=../backend-config/local.s3.tfbackend` on `terraform init`.
Its EKS deployment requires Floci to run from `outbox-pattern-cdc/ci/docker-compose.yml` (Docker network `floci-net`,
hostname `floci`, EKS network endpoint mode) together with the local Jenkins; `ci/reset-floci.sh` resets Floci fully
(including the ECR image volume `floci-aws-ecr-registry-data`, which otherwise survives restarts). See that README's
"Floci specifics" for EKS quirks (subnets, access entries, `tls-server-name`, the in-cluster `floci` Service).

## Commands

```bash
# Infrastructure (file-upload-demo creates its bucket on startup)
cd outbox-pattern-table/terraform && terraform init && terraform apply
cd outbox-pattern-cdc/terraform && terraform init -backend-config=../backend-config/local.s3.tfbackend && terraform apply

# Docker infrastructure for non-AWS demos
cd spring-redis-sentinel && docker compose up --build -d
cd spring-temporal && docker compose up -d

# outbox-pattern-cdc to EKS on Floci: Jenkins at http://localhost:8088 (admin/admin), job "outbox-pattern-cdc"
cd outbox-pattern-cdc/ci && docker compose up -d --build   # Jenkins builds the committed main branch

# Backend (run from the selected module or backend subdirectory)
cd <backend-dir> && ./gradlew bootRun
./gradlew test                                   # Spring/Gradle tests (Testcontainers needs Docker)
./gradlew test --tests 'com.example.outboxcdc.OutboxCdcFlowIT'           # single AWS/Floci class
./gradlew test --tests '*PaymentListenerTest.duplicateEventIsAcknowledged' # single AWS/Floci method
./gradlew bootJar                                # Redis, Temporal, REST/gRPC, and simple Spring apps

# Frontend
cd <demo>/frontend && npm install && npm run dev
npm run build     # tsc + vite build (type-check gate)
npm test          # vitest run
npx vitest run src/utils/format.test.ts
```

There is no lint setup; `npm run build` (tsc, strict) is the frontend type-check.

## Architecture conventions (Spring Boot modules)

- AWS clients come from Spring Cloud AWS auto-configuration (`spring.cloud.aws.endpoint/region/credentials` in
  `application.yml`) in the outbox demos; there are no hand-built `DynamoDbClient` beans. `config/DynamoTablesConfig`
  only exposes typed `DynamoDbTable<T>` beans. `file-upload-demo` instead builds its S3 client from `app.s3.*`.
- `config/AppProperties` is a `@ConfigurationProperties(prefix = "app")` record with nested records; table/queue names
  in `app.*` must match `terraform/variables.tf`.
- A `Clock` bean (`config/ClockConfig`) is injected wherever "now" matters so tests can pin time.
- Entities: `@DynamoDbBean @Data @Builder @NoArgsConstructor @AllArgsConstructor`, keys via
  `@Getter(onMethod_ = @DynamoDbPartitionKey)`.
- Constructor injection written by hand (no `@RequiredArgsConstructor`); packages split by feature
  (`order/`, `payment/`, `outbox/`, `web/`).
- Errors are RFC 7807 `ProblemDetail` via `web/GlobalExceptionHandler` (AWS `SdkException` becomes 502).
- Integration tests start their own `floci/floci:latest` Testcontainer and create resources with the raw AWS SDK
  (mirroring Terraform, because Terraform does not run in tests), then override `spring.cloud.aws.endpoint` via
  `@DynamicPropertySource`.
- Redis Sentinel modules use Spring Data Redis/Lettuce Sentinel configuration and should not hard-code the current master
  address in application code.
- Temporal modules use WorkflowClient/WorkerFactory beans plus Spring lifecycle hooks; workflow code must remain replay-safe.

## Outbox demos

Both solve the DynamoDB + SQS dual write and end in the same idempotent `PaymentListener` (`@SqsListener`): one
`transactWriteItems` doing a conditional put into the processed-events table (`attribute_not_exists(eventId)`) plus a
conditional order update (`status = PENDING` to `PAID`). Cancellation reason index 0 = duplicate, index 1 = order not
pending; both are acknowledged, anything else is rethrown for SQS redelivery/DLQ.

- **Polling table** (`outbox-pattern-table`): `OrderService` writes order + `OutboxEvent` in one transaction.
  `OutboxRelay` (`@Scheduled`) queries GSI `aggregationTypeStatus-index` (`Order#READY#<shard>`, `nextAttemptAt <= now`)
  across 4 shards, sends to SQS, and moves events READY to SENT (TTL) or, after 3 failures, DEAD. All status writes are
  conditional on `status = READY`.
- **CDC** (`outbox-pattern-cdc`): `OrderService` does a single `PutItem`, with no outbox table and no relay code. The table's
  DynamoDB Stream feeds an EventBridge Pipe (Terraform `aws_pipes_pipe`) that filters `eventName = INSERT` and
  reshapes the record with an input template into `PaymentEvent{eventId=$.eventID, orderId, amount=price}`. The
  stream `eventID` is the idempotency key. Renaming `Order.orderId` or `Order.price` breaks the Pipe's template.
