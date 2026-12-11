# aws-sqs-sns: event-driven user registration

A React form registers a user. `registration-service` stores the user in PostgreSQL (schema owned by Flyway,
password hashed with BCrypt) and puts a `UserRegisteredEvent` on SQS. `notification-worker` long-polls the queue,
publishes a welcome notification to SNS and only then deletes the message; messages that fail 3 times move to a DLQ.

Everything runs locally against **Floci** (local AWS emulator) and PostgreSQL with Docker Compose. The same Terraform
also deploys the stack to **AWS ECS Fargate** (ALB, RDS PostgreSQL 16, ECR, IAM) when `use_local_endpoint = false`.

## Decision: problem / alternatives / chosen approach

- **Problem:** Registration must remain responsive while welcome notifications are delivered reliably and failures are
  observable.
- **Alternatives:** Send synchronously from the registration request, run an in-process job, or publish directly to one
  consumer.
- **Chosen approach:** Queue a durable registration event on SQS, let a separate long-polling worker publish to SNS,
  acknowledge only after publish succeeds, and route repeated failures to a DLQ.

```mermaid
flowchart LR
    UI[React form] -->|REST| REG[Registration service]
    REG --> DB[(PostgreSQL)]
    REG -->|SendMessage| Q[SQS registration queue]
    Q -->|long poll| W[Notification worker]
    Q -->|3 failed receives| DLQ[SQS DLQ]
    W -->|Publish then DeleteMessage| SNS[SNS welcome topic]
    SNS --> EMAIL[Optional email]
    SNS --> AUDIT[SNS audit queue]
```

```
 browser ──► frontend (nginx :80) ──/api/*──► registration-service (:8080) ──► PostgreSQL (users)
                                                     │ SendMessage
                                                     ▼
                                aws-sqs-sns-user-registration-queue ──(3 failed receives)──► ...-dlq
                                                     │ ReceiveMessage (long poll 20 s)
                                                     ▼
                                       notification-worker (:8081)
                                                     │ Publish, then DeleteMessage
                                                     ▼
                                  aws-sqs-sns-user-welcome-topic ──► email subscription (optional)
                                                                 └─► ...-user-welcome-audit-queue (inspection)
```

## Layout

| Path | Contents |
|---|---|
| `settings.gradle`, `build.gradle` | Gradle multi-project root `aws-sqs-sns`: Java 21 toolchain, Spring Boot 3.5.7, AWS SDK v2 BOM, shared test deps |
| `registration-service/` | Spring Boot REST API: Web, Validation, Actuator, Data JPA, Flyway, `spring-security-crypto`, AWS SDK `sqs` |
| `notification-worker/` | Spring Boot SQS consumer: AWS SDK `sqs` + `sns`, Actuator health on 8081 |
| `frontend/` | React 19 + TypeScript + Vite + Tailwind CSS 4 + axios; nginx image |
| `infra/terraform/` | SQS, SNS, VPC, RDS, ECR, IAM, ALB, ECS Fargate (Floci or AWS) |
| `docker-compose.yml` | Floci, PostgreSQL 16 and the three application containers |

## Ports

| Component | Container port | Host port |
|---|---|---|
| frontend (nginx) | 80 | **5176** (Vite dev server also 5176) |
| registration-service | 8080 | **8092** |
| notification-worker | 8081 | **8093** |
| PostgreSQL | 5432 | 5432 (`POSTGRES_HOST_PORT` overrides) |
| Floci | 4566 | 4566 |

Host ports avoid the other demos of this repository. `spring-temporal` also binds 5432: either stop it or start this
stack with `POSTGRES_HOST_PORT=5433 docker compose ...`.

## Prerequisites

Docker (with Compose v2), Terraform >= 1.6 (or OpenTofu), AWS CLI v2. JDK 21 and Node 20+ only for running the
tests or the apps outside Docker.

This stack starts its **own** Floci on port 4566. Stop any other Floci first, for example the shared one from the
repository's root README or the `outbox-pattern-cdc` CI one:

```bash
docker stop floci 2>/dev/null || true
```

## Run it locally

All commands start in this folder (`aws-sqs-sns/`).

### 1. Start Floci and PostgreSQL

```bash
docker compose up -d floci postgres
docker compose ps        # both "healthy"
```

### 2. Provision the AWS resources in Floci

```bash
cd infra/terraform
terraform init
terraform apply          # use_local_endpoint = true by default; 51 resources
terraform output
cd ../..
```

This creates the queue, DLQ (redrive after `maxReceiveCount = 3`), SNS topic, audit queue + subscription, and, to
exercise the deployment code, the VPC, security groups, ALB, ECR repositories, IAM roles, ECS cluster, task definitions
and services in Floci. In Floci mode the ECS services have `desired_count = 0` (no images are pushed there), RDS is
skipped and the task definitions point at the Compose Postgres.

Floci is in-memory. After `docker compose down` / a Floci restart the Terraform state is stale:

```bash
cd infra/terraform && rm -f terraform.tfstate terraform.tfstate.backup && terraform apply
```

### 3. Build and start the application containers

```bash
docker compose up -d --build
docker compose ps        # registration-service, notification-worker and frontend become "healthy"
```

The Java images are built from this root folder (multi-stage, `./gradlew :<module>:bootJar` with the parent build),
so no local JDK is needed. Flyway runs `V1__create_users_table.sql` when `registration-service` starts:

```bash
docker compose logs registration-service | grep -i flyway
```

The services resolve the queue lazily, so starting them before step 2 is harmless: the worker logs
`Queue ... does not exist yet (run terraform apply)` and retries every 5 s.

### 4. Test the flow end to end

Open <http://localhost:5176>, fill in the form and submit. The success banner shows the `userId` and the status
`PENDING_VERIFICATION`. Submit the same email again to see the 409 "Email already registered" alert.

The same from the command line (through the frontend's nginx proxy, or directly on port 8092):

```bash
curl -i -H 'Content-Type: application/json' \
  -d '{"fullName":"Ada Lovelace","email":"ada@example.com","password":"analytical-engine"}' \
  http://localhost:5176/api/v1/users/register
# HTTP/1.1 201 ... {"userId":"...","email":"ada@example.com","status":"PENDING_VERIFICATION"}
# repeat: HTTP/1.1 409, invalid payload: HTTP/1.1 400 with an "errors" map per field
```

Persisted row (the password is a BCrypt hash):

```bash
docker compose exec postgres psql -U registration -d registration_db \
  -c "select id, full_name, email, status, left(password_hash, 7) as hash, created_at from users;"
```

SNS delivery in Floci (the audit queue receives every welcome notification, raw):

```bash
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_REGION=us-east-1
aws --endpoint-url http://localhost:4566 sqs receive-message \
  --queue-url http://localhost:4566/000000000000/aws-sqs-sns-user-welcome-audit-queue \
  --wait-time-seconds 5 --query 'Messages[0].Body' --output text
docker compose logs notification-worker | grep -E 'Received|Published'
```

The registration queue is empty afterwards (the worker deleted the message after publishing):

```bash
aws --endpoint-url http://localhost:4566 sqs get-queue-attributes \
  --queue-url http://localhost:4566/000000000000/aws-sqs-sns-user-registration-queue \
  --attribute-names ApproximateNumberOfMessages ApproximateNumberOfMessagesNotVisible
```

Dead-letter path: send a message the worker cannot parse. It is received 3 times (30 s visibility timeout each),
never deleted, and then moved to the DLQ, roughly 90 s later:

```bash
aws --endpoint-url http://localhost:4566 sqs send-message \
  --queue-url http://localhost:4566/000000000000/aws-sqs-sns-user-registration-queue --message-body 'not json'
sleep 100
aws --endpoint-url http://localhost:4566 sqs receive-message \
  --queue-url http://localhost:4566/000000000000/aws-sqs-sns-user-registration-dlq --query 'Messages[0].Body'
```

Health endpoints: <http://localhost:8092/actuator/health> (includes the `db` indicator) and
<http://localhost:8093/actuator/health> (includes `sqsPoller`, DOWN if the polling thread died).

### Stop

```bash
docker compose down        # keeps the Postgres volume
docker compose down -v     # also deletes the data
```

## Develop without containers

```bash
docker compose up -d floci postgres                # plus step 2
export JAVA_HOME=$(/usr/libexec/java_home -v 21)  # Gradle 9.2 needs JDK 21 here
AWS_ENDPOINT_URL=http://localhost:4566 ./gradlew :registration-service:bootRun   # :8080
AWS_ENDPOINT_URL=http://localhost:4566 ./gradlew :notification-worker:bootRun    # :8081
cd frontend && npm install && npm run dev          # http://localhost:5176
```

The Vite dev server proxies `/api` to `http://localhost:8092` (the Compose port). When `bootRun` serves the API on
8080 instead, either change the proxy target or set `VITE_API_BASE_URL=http://localhost:8080` (CORS allows
`http://localhost:5176` and `:5173`; configure with `CORS_ALLOWED_ORIGINS`).

## Tests

```bash
./gradlew build                         # unit, @WebMvcTest and Testcontainers ITs (needs Docker)
./gradlew :registration-service:test --tests '*RegistrationFlowIT'
cd frontend && npm test && npm run build
```

- `RegistrationFlowIT`: Postgres 16 + Floci containers; registers a user, checks the row and the SQS message, then 409.
- `NotificationFlowIT`: Floci; event on the queue ends up on the topic's audit queue and is deleted from the source.
- The ITs create the AWS resources with the SDK because Terraform does not run in tests.

## Configuration

| Variable | Service | Purpose |
|---|---|---|
| `AWS_ENDPOINT_URL` | both | Non-blank: endpoint override + static `test` credentials (Floci). Unset: default credential chain (ECS task role) |
| `AWS_REGION` | both | Default `us-east-1` |
| `SPRING_DATASOURCE_URL` / `_USERNAME` / `_PASSWORD` | registration-service | PostgreSQL connection |
| `SQS_QUEUE_URL` | both | Optional; resolved from the queue name with `GetQueueUrl` when unset |
| `SNS_TOPIC_ARN` | notification-worker | Welcome topic |
| `CORS_ALLOWED_ORIGINS` | registration-service | Comma separated |
| `VITE_API_BASE_URL` | frontend (build time) | Empty = same origin |
| `API_UPSTREAM` | frontend (runtime) | When set, nginx proxies `/api/` to it (Compose); unset on ECS, where the ALB routes `/api/*` |

## Deploy to AWS ECS

Requires AWS credentials for an account where you may create a VPC, RDS, ALB and ECS resources (this costs money).

```bash
cd infra/terraform
cp terraform.tfvars.aws.example terraform.tfvars   # use_local_endpoint = false, set notification_test_email
rm -f terraform.tfstate terraform.tfstate.backup   # the Floci state does not belong to the AWS account
terraform init && terraform apply

# Build and push the images (linux/amd64, the task definitions use X86_64)
ACCOUNT=$(aws sts get-caller-identity --query Account --output text)
REGISTRY=$ACCOUNT.dkr.ecr.us-east-1.amazonaws.com
aws ecr get-login-password | docker login --username AWS --password-stdin "$REGISTRY"
cd ../..
docker build --platform linux/amd64 -f registration-service/Dockerfile -t $REGISTRY/aws-sqs-sns/registration-service:latest .
docker build --platform linux/amd64 -f notification-worker/Dockerfile  -t $REGISTRY/aws-sqs-sns/notification-worker:latest .
docker build --platform linux/amd64 -t $REGISTRY/aws-sqs-sns/frontend:latest frontend
for s in registration-service notification-worker frontend; do docker push $REGISTRY/aws-sqs-sns/$s:latest; done

# Roll the services onto the pushed images
for s in frontend registration-service notification-worker; do
  aws ecs update-service --cluster aws-sqs-sns-cluster --service aws-sqs-sns-$s --force-new-deployment >/dev/null
done
terraform -chdir=infra/terraform output alb_url
```

What Terraform builds in AWS mode:

- VPC with 2 public subnets (ALB and Fargate tasks with public IPs, no NAT gateway) and 2 private subnets (RDS).
- Security groups: ALB 80 from anywhere; frontend 80 and registration-service 8080 only from the ALB; worker no
  ingress; RDS 5432 only from the registration-service security group.
- RDS PostgreSQL 16 `aws-sqs-sns-db`; the master password is generated by RDS into Secrets Manager and injected into
  the task as `SPRING_DATASOURCE_PASSWORD` via `secrets` (only the registration execution role can read it).
- ALB: `/api/*` to registration-service (health `/actuator/health`), everything else to frontend (`/healthz`).
- Task roles: registration-service `sqs:SendMessage`/`GetQueueUrl` on the queue; worker `sqs:ReceiveMessage`,
  `DeleteMessage`, `ChangeMessageVisibility`, `GetQueueUrl` on the queue and `sns:Publish` on the topic.
- `AWS_ENDPOINT_URL` is not set in the task definitions in AWS mode, so the SDK uses the regional endpoints.

`terraform destroy` removes everything (`skip_final_snapshot = true`, ECR `force_delete = true`).

## Design notes and known gaps

- **Dual write.** The SQS send happens inside the `@Transactional` registration after `saveAndFlush`: a failed send
  rolls back the insert (HTTP 502), and a duplicate email fails before anything is sent. A crash between the send and
  the commit can still publish an event for a user that does not exist. The `outbox-pattern-table` and
  `outbox-pattern-cdc` demos in this repository show how to close that gap.
- **At-least-once.** If the SQS delete fails after a successful SNS publish, the welcome notification is sent again.
  Consumers of the topic should de-duplicate on the `eventId` message attribute.
- **Poison messages** are not deleted; they go to the DLQ after 3 receives. Nothing alarms on or redrives the DLQ.
- No authentication, no email verification flow (users stay `PENDING_VERIFICATION`), HTTP only on the ALB.
- Fargate tasks get public IPs to avoid NAT gateway cost; production would use private subnets with NAT or VPC
  endpoints.
