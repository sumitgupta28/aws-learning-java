# Transactional Outbox (CDC) — Spring Boot + DynamoDB Streams + EventBridge Pipes + SQS on Floci

Order-service example of the transactional outbox pattern, CDC variant.
The polling-table variant lives in [`../outbox-pattern-table`](../outbox-pattern-table).

## The problem

Placing an order must (1) save the order and (2) tell other services about it. Writing to DynamoDB and then sending
to SQS is a dual write: if the app crashes between the two, the order exists but nobody hears about it (or the message
goes out for an order that was never saved). DynamoDB and SQS cannot share a transaction.

## Decision: problem / alternatives / chosen approach

- **Problem:** Publish a payment event after an order write commits without a vulnerable two-service write sequence.
- **Alternatives:** A polling outbox table with custom relay code, or synchronous DynamoDB/SQS calls in one request.
- **Chosen approach:** Treat the DynamoDB Stream as the outbox and use an EventBridge Pipe to filter, reshape, and
  forward committed inserts to SQS; the consumer deduplicates at-least-once delivery by stream `eventID`.

## How it works

```mermaid
flowchart LR
    UI[React UI] -->|POST order| OS[OrderService]
    OS -->|PutItem| ORD[(DynamoDB orders)]
    ORD -->|INSERT stream record| PIPE[EventBridge Pipe]
    PIPE -->|PaymentEvent| SQS[SQS]
    SQS --> PL[PaymentListener]
    PL -->|idempotent transaction| ORD
    PL --> PROC[(processed-events table)]
```

With change data capture there is **no outbox table and no relay code**. The table's own change log is the outbox:

```
 React UI ──POST /api/orders──▶ OrderService
                                  │  one plain PutItem (no transaction, no SQS call)
                                  └─▶ cdc_orders {orderId, bookIsbn, price, status=PENDING}
                                            │
                                            │  DynamoDB Stream (NEW_AND_OLD_IMAGES)
                                            ▼
                         EventBridge Pipe  cdc-order-inserts-to-sqs
                           source  : cdc_orders stream, TRIM_HORIZON, batch 1, 3 retries → pipe DLQ
                           filter  : {"eventName": ["INSERT"]}        ← MODIFY (status=PAID) is ignored
                           template: {"eventId": <$.eventID>,
                                      "orderId": <$.dynamodb.NewImage.orderId.S>,
                                      "amount":  <$.dynamodb.NewImage.price.N>}
                                            │
                                            ▼
                         SQS cdc-from-order-to-payment-queue  (3 receives → DLQ)
                                            │
 PaymentListener (@SqsListener)  ◀──────────┘
   one DynamoDB transaction:
     put cdc_processed_events{eventId}  if attribute_not_exists(eventId)   ← duplicates stop here
     update cdc_orders status=PAID      if status = PENDING
```

The event exists only once the write has committed, so it cannot be lost or published for an unsaved order.
Delivery is still **at-least-once** (Pipe retries, SQS redelivery), so the listener dedupes on the stream record's
`eventID`, which is unique per item change and stays the same across retries.

### CDC vs polling table

| | CDC (this folder) | Polling table |
|---|---|---|
| Application code | one `PutItem` | transaction + outbox entity + scheduled relay + sharding |
| Relay | managed (Pipe), scales with the stream | your `@Scheduled` job |
| Event shape | derived from the item change (input template) | any domain event you choose |
| Lifecycle visibility | none per event (Pipe metrics, DLQ) | READY / SENT / DEAD per row |
| Retention | stream keeps records 24 h | until TTL |

## Layout

| Folder | What |
|---|---|
| `terraform/` | **Data stack**: DynamoDB `cdc_orders` (stream on) and `cdc_processed_events`; SQS queue + DLQ; pipe DLQ; IAM role; EventBridge Pipe. |
| `terraform-platform/` | **Platform stack** (EKS deployment only): VPC + subnets, ECR repositories, IAM roles, EKS cluster `outbox-cdc` + node group, deployer access entry. |
| `backend-config/` | Terraform S3 backend settings (state bucket `tfstate-outbox-cdc` in Floci) for laptop (`local`) and Jenkins (`jenkins`). |
| `order-service-cdc/` | Java 21, Spring Boot 3.5, Gradle (Groovy DSL), Spring Cloud AWS 3.4 (SQS + DynamoDB enhanced client), Lombok `@Slf4j`, Actuator probes. Port **8091**. `Dockerfile` for the image. |
| `frontend/` | React 19 + TypeScript + Vite. Port **5175**, proxies `/api` to 8091. `Dockerfile` = nginx serving the bundle and proxying `/api`. |
| `deploy/helm/outbox-cdc/` | Helm chart: both Deployments + Services, ConfigMap/Secret, probes, PDB, IRSA-ready ServiceAccount, `helm test` smoke test. |
| `ci/` | Local Floci + Jenkins (`docker-compose.yml`, `jenkins/`), helper scripts. `../Jenkinsfile` is the pipeline. |

Ports and resource names (`cdc_` / `cdc-` prefix) differ from `file-upload-demo` (8080/5173) and
`outbox-pattern-table` (8090/5174), so all demos can share one Floci and run at the same time.

## Prerequisites

- Floci on port 4566. For the EKS deployment it must run from `ci/docker-compose.yml` (see below); for local dev
  `docker run -d --name floci -p 4566:4566 floci/floci:latest` is enough.
- Terraform 1.10+, JDK 21, Node 20+, AWS CLI
- Docker (also used by the backend integration test, which starts its own Floci container)

## Run

```bash
# 1. Infrastructure in Floci (state is stored in Floci S3; the script creates the bucket once)
./outbox-pattern-cdc/ci/bootstrap-state.sh
cd outbox-pattern-cdc/terraform
terraform init -backend-config=../backend-config/local.s3.tfbackend
terraform apply

# 2. Backend (separate terminal)
cd outbox-pattern-cdc/order-service-cdc
./gradlew bootRun

# 3. UI (separate terminal)
cd outbox-pattern-cdc/frontend
npm install
npm run dev
```

Open http://localhost:5175 and place an order. Within a second or so it goes **PENDING → PAID**; the
"Time to PAID" column shows the stream → Pipe → SQS → listener latency.

Or with curl:

```bash
curl -s -XPOST localhost:8091/api/orders -H 'Content-Type: application/json' -d '{"bookIsbn":"978-1","price":42.5}'
curl -s localhost:8091/api/orders/<orderId>
```

Inspect or pause the relay with the AWS CLI:

```bash
export AWS_ACCESS_KEY_ID=test AWS_SECRET_ACCESS_KEY=test AWS_REGION=us-east-1
aws --endpoint-url http://localhost:4566 pipes describe-pipe --name cdc-order-inserts-to-sqs
aws --endpoint-url http://localhost:4566 pipes stop-pipe  --name cdc-order-inserts-to-sqs   # orders stay PENDING
aws --endpoint-url http://localhost:4566 pipes start-pipe --name cdc-order-inserts-to-sqs   # backlog drains
```

Floci keeps data in memory by default. Terraform state lives in Floci S3 too, so after a Floci restart both are
gone together: run `bootstrap-state.sh`, `terraform init -reconfigure -backend-config=...` and `terraform apply` again.

## Deploy to EKS on Floci via Jenkins

Production-style path: the same app, packaged as images, deployed by a manually triggered Jenkins pipeline to an EKS
cluster that Floci emulates (a k3s container).

```
docker network floci-net
 ├─ floci    :4566   AWS emulator; starts the EKS cluster (k3s) and ECR registry as sibling containers
 │   └─ floci-aws-eks-outbox-cdc   namespace outbox-cdc: order-service-cdc (x2), frontend (x2)
 └─ jenkins  :8088   JDK 21, Node 20, docker CLI, AWS CLI v2, Terraform, kubectl, Helm
```

| Concern | How |
|---|---|
| Infrastructure | Terraform, two stacks with remote state in S3 + native lockfile: `terraform-platform/` (VPC, ECR, IAM, EKS) and `terraform/` (tables, queues, Pipe) |
| Images | Multi-stage Dockerfiles, non-root, tagged with the git SHA, pushed to IMMUTABLE ECR repos (existing tags are reused, never rebuilt) |
| Kubernetes | Helm chart, `helm upgrade --install --atomic --wait` (failed rollouts roll back), rolling updates with `maxUnavailable: 0`, liveness/readiness/startup probes, PDB, read-only root FS |
| Cluster auth | Jenkins assumes IAM role `outbox-cdc-deployer`, which has an EKS access entry with cluster-admin; no kubeconfig secrets |
| Verification | `helm test` pod places an order through the frontend Service and waits for PAID |
| Jenkins | Configuration as code (`ci/jenkins/casc.yaml`); the job is seeded with Job DSL; no SCM trigger: builds start only from **Build with Parameters** |

### Run

```bash
cd outbox-pattern-cdc/ci
docker compose up -d --build        # Floci + Jenkins on floci-net; first build of the Jenkins image takes a few minutes
```

1. Commit your changes: Jenkins checks out the **committed** `main` branch of this repo, mounted at `file:///repo`.
2. Open http://localhost:8088 (admin / admin, override with `JENKINS_ADMIN_PASSWORD`), job **outbox-pattern-cdc** →
   **Build with Parameters**:

   | Parameter | Default | Meaning |
   |---|---|---|
   | `ACTION` | `deploy` | `deploy`: test → terraform (platform, data) → build & push → helm upgrade → helm test. `destroy`: uninstall and destroy both stacks |
   | `RUN_TESTS` | `true` | Backend tests (incl. Testcontainers IT) and frontend build + tests |
   | `APPLY_INFRA` | `true` | Run Terraform; untick for app-only redeploys |
   | `IMAGE_TAG` | short git SHA | Tag to build/deploy; an existing tag is redeployed without rebuilding (rollback) |

3. Open the UI: `./port-forward.sh`, then http://localhost:5175.

Manual cluster access (the API endpoint only resolves on floci-net, so kubectl runs in a container there):

```bash
docker run --rm -it --network floci-net -v "$PWD/kubeconfig.sh:/kubeconfig.sh:ro" \
  -e AWS_ACCESS_KEY_ID=test -e AWS_SECRET_ACCESS_KEY=test -e AWS_DEFAULT_REGION=us-east-1 -e AWS_ENDPOINT_URL=http://floci:4566 \
  --entrypoint sh alpine/k8s:1.31.4 -c '/kubeconfig.sh outbox-cdc arn:aws:iam::000000000000:role/outbox-cdc-deployer && sh'
kubectl -n outbox-cdc get pods; kubectl -n outbox-cdc logs deploy/order-service-cdc
```

Reset everything (Floci restart, inconsistent state): `./reset-floci.sh`. It removes Floci, its EKS/ECR containers, the
ECR image volume and VPC networks, then starts Floci again; run the pipeline with `ACTION=deploy` afterwards.

### Floci specifics (found while building this)

- EKS needs real subnets (created in Floci EC2) and API access entries for a non-root IAM principal; the account root
  cannot be mapped, so CI uses the `outbox-cdc-deployer` role.
- In network endpoint mode the API certificate has no SAN for the container hostname; `ci/kubeconfig.sh` sets
  `tls-server-name: kubernetes` (CA verification stays on).
- Pods cannot resolve `floci`. The chart creates an in-cluster Service `floci` backed by an EndpointSlice with Floci's
  IP (`floci.address`, looked up by Jenkins each deploy), so the app keeps using `http://floci:4566`.
- ECR images pushed as `000000000000.dkr.ecr.us-east-1.localhost:4566/...` are pullable by the cluster unchanged (Floci
  injects a registry mirror into k3s).
- The ECR registry stores images in Docker volume `floci-aws-ecr-registry-data`, which survives Floci restarts; a fresh
  Floci re-adopts those repositories and Terraform fails with `RepositoryAlreadyExistsException`. `reset-floci.sh`
  removes the volume.
- Docker Desktop's proxy occasionally times out on pushes; the pipeline retries `docker push` 3 times.

On real AWS the same chart works with `values-<env>.yaml`: empty `aws.endpoint`, `aws.staticCredentials.enabled=false`,
`serviceAccount.roleArn` set (IRSA), no `floci.address`; Jenkins would assume a role instead of using static keys, and
builds would run on ephemeral agents rather than the controller.

## API

| Method | Path | Body | Returns |
|---|---|---|---|
| POST | `/api/orders` | `{bookIsbn, price}` | 201 `Order` |
| GET | `/api/orders` | — | newest 100 orders |
| GET | `/api/orders/{orderId}` | — | `Order`, or 404 |

## Configuration (`order-service-cdc/src/main/resources/application.yml`)

| Property | Default | Notes |
|---|---|---|
| `spring.cloud.aws.endpoint` | `http://localhost:4566` | Remove for real AWS |
| `app.tables.orders` | `cdc_orders` | Stream-enabled source of the Pipe |
| `app.tables.processed-events` | `cdc_processed_events` | Listener idempotency markers |
| `app.sqs.payment-queue` | `cdc-from-order-to-payment-queue` | Target of the Pipe |
| `logging.level.com.example.outboxcdc` | `DEBUG` | Logs every order and payment |

Names must match `terraform/variables.tf`. The Pipe's input template reads the item attributes `orderId` and
`price`: renaming them in `Order` breaks the message mapping.

## Tests

```bash
cd outbox-pattern-cdc/order-service-cdc && ./gradlew test   # unit + WebMvc + end-to-end IT (Testcontainers Floci)
cd outbox-pattern-cdc/frontend && npm test              # Vitest
```

The integration test creates the stream-enabled table, the queue and the Pipe with the AWS SDK (mirroring
`terraform/`), then checks that an order placed through the service is relayed by the Pipe and becomes PAID, and that
a duplicated payment event is applied exactly once.

## Demo limitations

- `GET /api/orders` scans the whole table; fine for a demo, not for production.
- The IAM role and policy are created for realism; Floci does not enforce them.
- Stream records older than 24 h are gone: if the Pipe is stopped longer than that, events are lost.
- The pipe DLQ and consumer DLQ are not monitored or replayed; production would alert on them.
- The listener drops events for orders that are missing or not PENDING (logged as a warning) instead of retrying.
- No authentication.
- EKS deployment: Jenkins builds on the controller (production would use ephemeral agents); the Terraform state bucket
  and the Floci credentials are demo-grade; images are not signed or scanned beyond ECR's scan-on-push flag.
