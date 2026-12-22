# High-Availability E-Commerce / Order API Requirements

## Purpose

Build a production-style, highly available order-processing API that demonstrates a hybrid AWS VPC architecture using
Amazon ECS on Fargate, RDS PostgreSQL, DynamoDB, EC2 tooling, IAM, CloudWatch, and Route 53.

The project is an isolated learning demo under `high-availability-e-commerce/`.

The backend starts as a modular monolith with independently owned Product, Inventory, Cart, and Order features. It must
remain one deployable Spring Boot application until the local and AWS flows are stable. The package and Gradle structure
must then allow these features to become separate Gradle modules and, later, separate services without exposing
entities or repositories across feature boundaries.

The project root must contain two top-level modules:

- `e-commerce-backend/` for all Spring Boot, Gradle, Docker image, and Java test assets.
- `e-commerce-infra/` for all Terraform and AWS infrastructure assets.

Root-level files provide shared documentation and local orchestration only. Java package directories must contain code,
not documentation.

> **Implementation note:** Validate the full supported infrastructure and application workflow locally against Floci
> before provisioning real AWS infrastructure. Floci is the required local implementation of VPC, ECS/Fargate, RDS
> PostgreSQL, DynamoDB, EC2, IAM, CloudWatch, and Route 53 for this project. Use the same Terraform modules locally and
> in AWS wherever possible, with environment-specific endpoint and behavior configuration. Complete the local
> end-to-end milestone before beginning real-AWS deployment.

## Goals

- Deploy a Spring Boot API in private subnets across two Availability Zones.
- Expose the API through an Application Load Balancer in public subnets.
- Keep transactional inventory and order data in Multi-AZ RDS PostgreSQL.
- Keep high-churn shopping-cart and idempotency data in DynamoDB.
- Eliminate direct SSH access and use AWS Systems Manager Session Manager for private tooling access.
- Provision the complete environment with Terraform.
- Prove availability, isolation, retry safety, monitoring, and recovery through documented exercises.
- Preserve clear feature ownership so Product, Inventory, Cart, and Order can be extracted independently.
- Add a React and Tailwind UI after the backend and infrastructure milestones are stable.
- Support separate shopping-user and admin-user experiences, with role authorization enforced by the backend.

## Functional requirements

### Product catalog

- The API must list products.
- The API must retrieve one product by identifier.
- Product data must be stored in PostgreSQL.
- Product responses must use immutable DTO records and must not expose JPA entities.
- Product administration, including create, update, and deactivate operations, is reserved for admin users.

### Shopping cart

- A client must be able to create or retrieve a cart.
- A client must be able to add, update, or remove cart items.
- A client must be able to clear a cart.
- Cart data must be stored in DynamoDB.
- Abandoned carts must expire through DynamoDB TTL.
- A cart belongs to an authenticated shopping user when authentication is introduced.

### Inventory

- Product inventory must be stored in PostgreSQL.
- Order placement must reserve stock atomically.
- Concurrent order requests must not oversell inventory.
- Inventory reservations must be released when a pending order is cancelled or fails.
- Inventory reads are available to application workflows; inventory updates are reserved for admin users.

### Orders

- A client must be able to submit an order from a shopping cart.
- A client must be able to retrieve an order by identifier.
- An order must contain a stable identifier, status, monetary total, and line items.
- Order and inventory changes must occur in one PostgreSQL transaction.
- Supported order states must include `CREATED`, `PENDING`, `CONFIRMED`, and `CANCELLED`.
- A successful order must clear the associated cart.
- Shopping users may access only their own carts and orders.
- Admin users may inspect and manage orders without receiving shopping-cart privileges unless explicitly granted.

### Idempotency

- Order submission must require an idempotency key.
- Repeating the same key and payload must return the original result.
- Reusing a key with different payload data must return a conflict.
- Idempotency records must be stored in DynamoDB and expire through TTL.

### API behavior

- REST endpoints must use DTO-based JSON request and response models.
- Jakarta Validation must reject invalid request payloads.
- Errors must use RFC 7807 `ProblemDetail` responses.
- Swagger/OpenAPI documentation must describe all public endpoints.
- Health, readiness, and metrics endpoints must be available for platform checks.

## Non-functional requirements

### Availability

- ECS tasks must run in two Availability Zones.
- The ECS service must maintain at least two tasks in the deployed environment.
- RDS PostgreSQL must use Multi-AZ deployment.
- The ALB must route traffic only to healthy targets.
- ECS must replace unhealthy tasks without manual intervention.
- Deployments must stop and roll back when health checks fail.

### Security

- ECS tasks and RDS must run in private subnets.
- RDS must not have a public IP address or internet-reachable security-group rule.
- The tooling EC2 instance must be private.
- Port 22 must not be open; access must use SSM Session Manager.
- IAM roles must use least-privilege permissions and must not use long-lived AWS access keys.
- Database credentials must be stored in AWS Secrets Manager.
- Data must be encrypted in transit and at rest.
- The ALB must terminate HTTPS when a domain and ACM certificate are configured.

### Observability

- Application logs must use structured JSON with request and correlation identifiers.
- ECS CloudWatch Container Insights must be enabled.
- Dashboards must show:
  - ALB request count, latency, and 4xx/5xx rates
  - Healthy and unhealthy ECS targets
  - ECS CPU and memory utilization
  - RDS CPU, connections, storage, and failover events
  - DynamoDB throttling and consumed capacity
- Alarms must cover unhealthy targets, elevated 5xx errors, high latency, ECS resource saturation, RDS storage, and
  DynamoDB throttling.
- Alarms must publish notifications through SNS.

### Performance and cost

- The API must use asynchronous/non-blocking network calls where required by the AWS clients but does not require a
  reactive application stack.
- Shopping-cart operations must use DynamoDB rather than RDS.
- Development environments must use the smallest practical ECS, RDS, and NAT configuration.
- NAT Gateway cost choices must be configurable per environment.
- No production capacity target is required for this learning demo.

## Architecture requirements

### Network

- Create one VPC spanning two Availability Zones.
- Create:
  - Two public ALB subnets
  - Two private application subnets
  - Two isolated database subnets
- Provide outbound internet access from private workloads through NAT.
- Use VPC endpoints for supported AWS services where they reduce NAT usage or improve private connectivity.
- Use explicit route tables and security groups.
- Restrict traffic by security-group chaining:

```text
Internet -> ALB security group -> ECS security group -> RDS security group
SSM tooling security group -> RDS security group
```

### Application platform

- Implement the backend with Java 21 and Spring Boot 3.5.
- Use Gradle with the Groovy DSL.
- Start with one Gradle project and one Spring Boot application (a modular monolith), not independent services.
- Keep feature code in Product, Inventory, Cart, and Order package roots.
- Features may depend only on another feature's public DTO and gateway/service contract, never its repository or entity.
- Cross-feature calls must be replaceable with an HTTP or messaging adapter when a feature becomes a service.
- Each feature must own its JPA entities, DynamoDB mapping, migrations, API DTOs, and focused tests.
- The long-term Gradle target is a multi-module build with Product, Inventory, Cart, and Order modules plus a shared
  application and common-contract module. This split is deferred until the modular-monolith milestone is complete.
- Build a multi-stage, non-root container image.
- Push the image to Amazon ECR.
- Run the service on ECS Fargate in private application subnets.
- Configure ECS auto-scaling for CPU and memory.
- Enable deployment circuit breaker and automatic rollback.

### Data

- Use RDS PostgreSQL for products, inventory, orders, and order line items.
- Product and Inventory must use separate tables and domain aggregates even while sharing PostgreSQL locally.
- Use Flyway for all PostgreSQL schema changes.
- Use DynamoDB for carts and order idempotency records.
- Use a `Clock` bean for time-dependent behavior so tests can control timestamps.

### User interface and authorization

- Add a React 19, TypeScript, Vite, and Tailwind frontend after the backend behavior and role boundaries are stable.
- The UI must provide separate login paths and navigation for:
  - `SHOPPER`: product browsing, shopping cart, checkout, and own-order history
  - `ADMIN`: product management, inventory management, and order administration
- Authentication and role selection must be implemented through a real identity boundary; the UI must not infer or
  self-assert privileged roles.
- Backend authorization must enforce roles on every protected Product, Inventory, Cart, and Order endpoint.
- Product and Inventory mutation endpoints must remain absent or disabled until admin authorization is implemented.
- The API must return `401` for unauthenticated requests and `403` for authenticated users without the required role.
- Shared UI code may be reused, but shopper and admin routes, permissions, and API capabilities must remain explicit.

### Tooling access

- Run a locked-down EC2 instance in a private subnet.
- Install PostgreSQL and application debugging tools through user data.
- Attach the SSM managed-instance permissions required for Session Manager.
- Access the instance only through `aws ssm start-session`.

## Local development requirements

- Local development must not require an AWS account.
- Docker Compose must start Floci from the available Docker image for supported AWS API emulation.
- The initial local milestone must apply the Terraform stack against Floci rather than creating resources manually.
- AWS clients must target `http://localhost:4566` for the local profile and use test credentials.
- Terraform must use Floci endpoint overrides for local development and standard AWS endpoints for cloud environments.
- Local infrastructure validation must cover all services required by the design:
  - VPC subnets, route tables, security-group policy, and `nftables`-based enforcement
  - ECS/Fargate task definitions, `awsvpc` networking, real Docker task execution, health, and service replacement
  - RDS PostgreSQL lifecycle, connectivity, snapshots, backups, JDBC access, traffic handling, and IAM database
    authentication
  - DynamoDB cart and idempotency tables, conditional writes, streams, TTL metadata, and relevant queries
  - Private EC2-based tooling containers, SSM-compatible command execution, and Session Manager access
  - IAM users, roles, groups, instance profiles, policies, trust relationships, STS, and SigV4/IAM enforcement
  - CloudWatch log groups, log streams, Insights queries, custom metrics, and alarms
  - Route 53 hosted-zone and record management, health checks, and private-hosted-zone resolution
- The application must use the PostgreSQL connection details exposed by the Floci RDS environment for transactional
  data.
- The local application container must run through Floci ECS rather than through a separate application-specific
  Docker Compose service.
- Direct Docker PostgreSQL, DynamoDB Local, or other standalone emulators are not part of the primary local workflow.
  They may be added only as isolated fallbacks for a focused gap that Floci cannot represent.
- Local validation must cover the container image, database migrations, actuator health checks, and end-to-end
  Floci-backed cart, idempotency, inventory, and order flows.
- Floci validation must cover API compatibility, resource wiring, network policy, container startup, and observability.
  It does not prove physical Availability Zone isolation, real-AWS Multi-AZ failover, managed-service durability, or
  AWS production-scale performance; those remain real-AWS validation exercises.
- The Floci support matrix must be verified at the start of implementation for ALB, ECR, ACM, and SNS because those
  services are not listed in the supplied compatibility table. If an API is unavailable:
  - Keep the same AWS Terraform code behind an environment feature switch.
  - Use a documented local-compatible transport or preloaded image for local ECS validation.
  - Validate the unavailable service explicitly during the real-AWS phase.
  - Do not silently substitute a different emulator or omit the gap from the README.
- The service must run from `e-commerce-backend/` with `./gradlew bootRun`.
- Tests must run from `e-commerce-backend/` with `./gradlew test`.
- Integration tests must use Floci for supported AWS behavior. Testcontainers or isolated Docker dependencies may be
  used only for focused tests that target a documented Floci gap.
- The application must expose configurable ports and resource names without colliding with other repository demos.
- The local Floci startup, data reset, credential, endpoint, and port-collision behavior must be documented.
- Floci state must be treated as ephemeral unless persistence is explicitly enabled. The reset workflow must account
  for stale Terraform state and recreate resources when Floci is restarted without persistent state.

## Infrastructure requirements

- Terraform must manage the VPC, ALB, ECS, ECR, RDS, DynamoDB, EC2 tooling host, IAM, Route 53, CloudWatch, SNS, and
  related networking resources.
- The same Terraform modules must be applicable to Floci and AWS wherever the required Floci APIs exist, with `local`
  and `aws` environment values controlling endpoints, feature switches, resource sizing, and persistence.
- Terraform must separate reusable modules from environment configuration.
- The implementation must support at least `local`, `dev`, and `production` environments.
- Terraform state handling, locking, and backend setup must be documented.
- `terraform fmt -check`, `terraform validate`, a Floci plan/apply, and an AWS plan review must be part of verification.

## Testing requirements

- Add unit tests for service and domain behavior.
- Add repository and integration tests for PostgreSQL and DynamoDB.
- Add infrastructure smoke tests that inspect Floci resources and verify the expected VPC, IAM, ECS, RDS, DynamoDB, EC2,
  CloudWatch, and Route 53 wiring after Terraform apply.
- Verify:
  - Order creation
  - Inventory reservation and concurrent-order protection
  - Duplicate idempotency-key handling
  - Conflicting idempotency-key payload rejection
  - Validation and RFC 7807 errors
  - Cart expiry data behavior
  - ECS health endpoints locally and ALB health endpoints when locally supported or during real-AWS validation
  - ECS task replacement after a stopped task
  - PostgreSQL connectivity from the ECS network
  - SSM Session Manager access to the private tooling workload without port 22
  - IAM denial and allow paths
  - CloudWatch logs, metrics, and alarms
  - Route 53 record and private-zone resolution
- The Java test suite and infrastructure validation commands must pass before deployment.
- Add architecture tests before the multi-module extraction to reject direct cross-feature repository/entity access.
- Add role authorization and ownership tests before exposing shopper/admin UI capabilities.
- Add frontend type-check and test commands when the React application is introduced.

## Delivery phases

1. Create the Gradle project, local profiles, Floci Docker configuration, and base documentation.
2. Build Terraform local-environment configuration and prove VPC, IAM, ECS, RDS, DynamoDB, EC2/SSM, CloudWatch, and
   Route 53 resources can be applied to Floci.
3. Confirm local support gaps for ALB, ECR, ACM, and SNS and record the exact fallback or feature switch for each.
4. Implement Product, Inventory, Cart, and Order as independently owned features inside one modular Spring Boot app.
5. Add PostgreSQL transactions, Floci-backed DynamoDB carts, idempotency, and focused tests.
6. Package the API image, deploy it through Floci ECS, and verify the complete supported local workflow.
7. Verify local security and operations: network policy, SSM, IAM enforcement, logs, metrics, alarms, DNS, and task
   recovery.
8. Add the real-AWS environment, including HTTPS, ALB behavior, RDS Multi-AZ, sizing, persistence, and deployment
   safeguards.
9. Add CI/CD for architecture rules, tests, image publishing, Floci/Terraform checks, AWS infrastructure review, and ECS
   deployment.
10. Add authentication and backend role/ownership enforcement.
11. Build the React/Tailwind shopper and admin applications with separate role-based routes.
12. Run real-AWS availability, Multi-AZ failover, retry, security-isolation, and recovery exercises.
13. Extract Product, Inventory, Cart, and Order into Gradle modules/services when operational boundaries justify it.
14. Complete operational, cost, teardown, Floci-reset, and known-gap documentation.

## Acceptance criteria

- The documented local workflow starts Floci from its Docker image and requires no AWS account.
- Terraform successfully provisions the complete supported stack against Floci at `http://localhost:4566`.
- The application runs as a Floci ECS task and uses Floci RDS PostgreSQL, DynamoDB, IAM, CloudWatch, and Route 53
  integrations.
- Containerized local validation succeeds with Flyway migrations, actuator health endpoints, structured CloudWatch
  logs, metrics, alarms, and private DNS resolution.
- The local tooling workload is reachable through SSM-compatible Session Manager without inbound port 22.
- A client can create a cart and submit an idempotent order.
- Product, Inventory, Cart, and Order own distinct tables/mappings and communicate only through public feature
  contracts.
- Backend tests enforce the modular-monolith boundaries.
- Concurrent requests cannot reduce inventory below zero.
- Duplicate requests do not create duplicate orders.
- The application runs on at least two healthy ECS tasks in different Availability Zones.
- ECS recovers automatically after a task is stopped.
- RDS is Multi-AZ and has no public accessibility.
- DynamoDB handles cart and idempotency storage without placing high-churn data in RDS.
- The tooling instance is reachable through SSM without inbound port 22.
- Public traffic reaches ECS only through the ALB.
- CloudWatch dashboards and alarms expose application and infrastructure health.
- `cd e-commerce-backend && ./gradlew test`, `terraform validate`, and the documented smoke tests succeed.
- `terraform destroy` removes the environment, with data-retention and deletion-protection behavior clearly documented.
- When the UI is implemented, shopper users cannot invoke admin capabilities and admin users receive only explicitly
  granted shopper capabilities.

## Out of scope

- Payment gateway integration
- Shipment and carrier integration
- Multi-region active-active deployment
- Disaster recovery across AWS Regions
- Production-scale load and capacity certification
