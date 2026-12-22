# High-Availability E-Commerce / Order API

A Java 21 and Spring Boot 3.5 learning project for a modular-monolith commerce backend that can evolve into separate
Product, Inventory, Cart, and Order services. The deployment target is a two-AZ ECS/Fargate environment with
PostgreSQL transactions, DynamoDB carts and idempotency, a private AWS network, and zero-SSH SSM tooling access.

The current milestone runs the local data layer through Floci and the API in a development container on the same
Docker network. The later infrastructure milestone will deploy the application through Floci ECS before moving to AWS.

The project root contains two modules:

- `e-commerce-backend`: the independently runnable Spring Boot/Gradle application.
- `e-commerce-infra`: Terraform modules and environment configuration.

## Decision: problem / alternatives / chosen approach

- **Problem:** A local-only API can drift from AWS deployment behavior, while building directly in AWS makes feedback
  slow and expensive.
- **Alternatives:** Standalone PostgreSQL and DynamoDB Local, or implementing only an AWS deployment.
- **Chosen approach:** Use Floci as the local AWS control plane, provision RDS PostgreSQL and DynamoDB with Terraform,
  run one modular-monolith container on the Floci network, and enforce feature contracts so each business capability
  can be extracted later. Real AWS Multi-AZ and managed-network validation remains a separate deployment phase.

## Architecture

```mermaid
flowchart LR
    Client --> API[Modular Monolith]
    API --> Product[Product feature]
    API --> Inventory[Inventory feature]
    API --> Cart[Cart feature]
    API --> Order[Order feature]
    Product --> RDS[(Floci RDS PostgreSQL)]
    Inventory --> RDS
    Order --> RDS
    Cart --> DDB[(Floci DynamoDB)]
    DDB --> Carts[Carts and TTL]
    DDB --> Idempotency[Order idempotency]
    RDS --> Products[Products]
    RDS --> Stocks[Inventory]
    RDS --> Orders[Orders and lines]
    Terraform -->|AWS APIs on port 4566| Floci
    Floci --> RDS
    Floci --> DDB
```

## Local Docker/Floci network topology

This diagram represents the current [docker-compose.yml](./docker-compose.yml) topology:

```mermaid
flowchart TB
    subgraph Host["Host machine"]
        Browser["Browser / curl"]
        Terraform["Terraform / AWS CLI"]
        Port8099["localhost:8099<br/>ORDER_SERVICE_HOST_PORT"]
        Port4566["localhost:4566<br/>FLOCI_HOST_PORT"]
        DockerEngine["Docker Engine<br/>/var/run/docker.sock"]
    end

    subgraph HaeNet["Docker network: hae-net"]
        subgraph Direct["Started directly by Docker Compose"]
            API["order-service-dev<br/>development profile<br/>container port 8099"]
            Floci["hae-floci<br/>container port 4566"]
        end

        subgraph Managed["Started by Floci through the Docker socket"]
            RdsBackend["RDS PostgreSQL backend"]
            EcsTask["Future ECS/Fargate task containers"]
        end
    end

    FlociData[("Named volume<br/>hae-floci-data<br/>mounted at /app/data")]

    Browser --> Port8099
    Port8099 --> API
    Terraform --> Port4566
    Port4566 --> Floci
    API -->|"AWS SDK<br/>http://floci:4566"| Floci
    API -->|"JDBC<br/>floci:RDS_PROXY_PORT (7001 by default)"| Floci
    Floci -->|"FLOCI_SERVICES_RDS_DOCKER_NETWORK=hae-net"| RdsBackend
    Floci -->|"FLOCI_SERVICES_ECS_DOCKER_NETWORK=hae-net"| EcsTask
    Floci <-->|"Docker socket control"| DockerEngine
    Floci --- FlociData
```

`hae-net` is the only Compose-managed application network. Floci is configured to place Docker-backed RDS and ECS
workloads on that network, allowing its API and RDS proxies to communicate with generated backend containers.
`order-service-dev` is a direct Compose service only for the current development milestone; the later ECS milestone
will replace it with a Floci-managed task. The `development` profile must be selected to start the API container.

## Project layout

| Path | Purpose |
|---|---|
| `e-commerce-backend/` | Spring Boot modular monolith, Gradle wrapper, tests, and Dockerfile |
| `e-commerce-infra/terraform/local/` | Floci-targeted RDS and DynamoDB resources |
| `docker-compose.yml` | Root-level Floci and backend development orchestration |
| `requirements.md` | Full functional, infrastructure, and delivery requirements |

## Backend feature layout

All backend code is under `e-commerce-backend/src/main/java/com/example/highavailabilityecommerce/`:

| Feature | Ownership |
|---|---|
| `product` | PostgreSQL product catalog. Product availability is read through the Inventory boundary. |
| `inventory` | PostgreSQL stock records. Other features use `InventoryGateway`, not its entity or repository. |
| `cart` | High-churn Floci/AWS DynamoDB shopping-cart items and TTL. |
| `order` | PostgreSQL order aggregates and DynamoDB idempotency claims. |

## Modular boundaries

| Feature | Owns | Public boundary consumed by other features |
|---|---|---|
| Product | Product catalog entity/repository | `ProductCatalog` and product DTOs |
| Inventory | Stock entity/repository | `InventoryGateway` and inventory DTOs |
| Cart | DynamoDB cart records | `CartGateway` and cart DTOs |
| Order | Order aggregate and idempotency coordination | Order DTOs and REST API |

Features do not access another feature's JPA entity or repository. ArchUnit tests enforce this boundary. The initial
application remains one deployable Gradle project; a future multi-module/service extraction can replace gateway
implementations with HTTP or messaging adapters.

## Planned React application

The UI is intentionally deferred. It will use React 19, TypeScript, Vite, and Tailwind with two role-specific
experiences:

- **SHOPPER:** browse products, manage a cart, place an order, and view owned orders.
- **ADMIN:** manage products, inventory, and orders.

Backend authorization and ownership checks must be complete before mutation endpoints or privileged UI routes are
enabled. The current inventory administrative update remains at the service layer only and is not exposed by the API
until authentication is implemented.

## Prerequisites

- Java 21
- Docker and Docker Compose
- Terraform 1.8 or newer
- AWS CLI 2
- `curl` and `jq` for the verification flow

## Start Floci

Run from `high-availability-e-commerce/`:

```bash
docker compose up -d floci
docker compose ps
```

Expected result: `hae-floci` is healthy and port `4566` is available.

Floci launches ECS and RDS-backed containers on `hae-net`. This keeps the emulator proxy, PostgreSQL backend, and
application tasks on one reproducible project network without manually attaching Floci to Docker's reserved `bridge`
network.

If port `4566` is already used by another AWS demo, stop that demo's Floci container first. This repository's demos
share the standard endpoint and must not run multiple Floci instances on the same host port.

## Provision local infrastructure

```bash
cd e-commerce-infra/terraform/local
terraform init
terraform fmt -check
terraform validate
terraform apply
```

Terraform provisions:

| Resource | Local name |
|---|---|
| RDS PostgreSQL | `hae-order-db` |
| DynamoDB carts | `hae-carts` |
| DynamoDB idempotency | `hae-order-idempotency` |

The Floci RDS proxy currently uses port `7001`. If local state contains a different allocation, inspect it with:

```bash
aws --endpoint-url http://localhost:4566 \
  rds describe-db-instances \
  --db-instance-identifier hae-order-db
```

Set `RDS_PROXY_PORT` when starting the development application if Floci allocated a different proxy port.

## Start the API

Return to the project root and start the development container:

```bash
cd ../../..
docker compose --profile development up -d --build order-service-dev
```

Expected result: the application listens on `http://localhost:8099` and Flyway reports schema version `v3`.

Health and API documentation:

```bash
curl http://localhost:8099/actuator/health
curl http://localhost:8099/v3/api-docs
```

Run host-side unit tests independently of Floci:

```bash
cd e-commerce-backend
./gradlew test
```

## End-to-end verification

```bash
cart=$(curl -sS -X POST http://localhost:8099/api/v1/carts)
cart_id=$(printf '%s' "$cart" | jq -r .cartId)

curl -sS -X PUT "http://localhost:8099/api/v1/carts/$cart_id/items" \
  -H 'Content-Type: application/json' \
  -d '{"productId":"11111111-1111-1111-1111-111111111111","quantity":2}'

curl -sS -X POST http://localhost:8099/api/v1/orders \
  -H 'Content-Type: application/json' \
  -H 'Idempotency-Key: local-order-001' \
  -d "{\"cartId\":\"$cart_id\"}"
```

Expected result: a `CONFIRMED` order with a total of `25.00`.

Repeat the order request with the same key and payload. It must return the same order identifier and must not reduce
inventory again. Reuse the key with another cart identifier and expect HTTP `409`.

## Reset local data

Destroy Terraform resources, remove application containers, and reset Floci:

```bash
cd e-commerce-infra/terraform/local
terraform destroy

cd ../../..
docker compose --profile development down
docker compose down -v
```

Floci state is persistent through the `hae-floci-data` volume until the final `-v` command. If Floci is restarted
without its volume, Terraform state becomes stale; delete local state or rerun `terraform destroy` before applying the
resources again.

## Current verification status

- `cd e-commerce-backend && ./gradlew test` passes.
- ArchUnit feature-boundary tests pass.
- Product and Inventory use separate entities and PostgreSQL tables.
- Terraform applies RDS PostgreSQL and both DynamoDB tables to Floci.
- Flyway applies schema version `v3`.
- Cart create/update uses Floci DynamoDB.
- Order creation uses Floci RDS PostgreSQL.
- Inventory is reduced transactionally.
- Duplicate idempotency requests return the original order.
- Conflicting idempotency payloads return HTTP `409`.

## Planned next phase

Expand Terraform to VPC, IAM, ECR or a preloaded-image fallback, ECS/Fargate, EC2/SSM tooling, CloudWatch, and Route 53.
Validate the deployed task through Floci ECS before introducing the production AWS `dev` and `production`
environments. Then add shopper/admin authentication and the React/Tailwind UI before extracting the feature packages
into Gradle modules or independent services.

See [requirements.md](./requirements.md) for the complete scope and acceptance criteria.

