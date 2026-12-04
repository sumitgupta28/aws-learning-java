# rest-grpc-communication

Hybrid REST + gRPC microservices demo. The browser talks **REST** to `order-service`; `order-service` talks
**gRPC** to the internal `payment-service`. Both persist to their own PostgreSQL database through JPA + Flyway.
A **Payment Outcome Selector** in the UI makes `payment-service` approve, decline, time out or be unavailable,
so you can watch gRPC deadlines, retries and error translation to RFC 7807 happen.

```
 Browser ──HTTP──▶ frontend-ui (nginx :80)            ┌──────────── PostgreSQL ────────────┐
                     │ /api/* proxy                    │  order_db            payment_db    │
                     ▼                                 └──────▲──────────────────▲──────────┘
                order-service (REST :8080) ──gRPC/HTTP2──▶ payment-service (gRPC :9090, actuator :8082)
                  POST/GET /api/v1/orders    dns:/// + round_robin, 2s deadline,
                                             retry ×3 on UNAVAILABLE (service config)
```

| Module | What | Port (host) |
|---|---|---|
| `frontend-ui/` | React 19 + TS + Vite, served by nginx in Docker/K8s | 5177 |
| `proto-contracts/` | `payment.proto` → Java messages + grpc-java stubs (Gradle protobuf plugin) | – |
| `order-service/` | Spring Boot REST API, gRPC client, `order_db` | 8094 (container 8080) |
| `payment-service/` | Spring Boot gRPC server, `payment_db` | 9090 gRPC, 8082 actuator |
| `helm/rest-grpc-communication/` | Single umbrella chart (all components + Postgres) | – |

Stack: Java 21, Spring Boot 3.5, `net.devh` grpc-spring-boot-starter 3.1 (grpc-java 1.63), Spring Data JPA, Flyway,
Micrometer Tracing (OTel bridge), Gradle (Groovy, multi-project), Postgres 16.

## Flow

1. UI sends `POST /api/v1/orders` with `userId`, line items, `totalAmount`, `currency`, `paymentMethodToken`, `simulationMode`.
2. `order-service` validates (bean validation + recomputes the total from line items), stores the order as `PENDING`.
3. Outside any DB transaction it calls `PaymentService/InitiatePayment` with `idempotencyKey = orderId`.
4. It stores `CONFIRMED` + `transactionId`, or `FAILED` + reason, plus `paymentAttempts` and `paymentLatencyMs`.

| `simulationMode` | payment-service does | gRPC result | HTTP to UI |
|---|---|---|---|
| `APPROVE` | stores `APPROVED` payment | OK / `APPROVED` | `201` order `CONFIRMED` |
| `DECLINE` | stores `DECLINED` payment, reason "Card declined by issuer" | OK / `DECLINED` | `402` ProblemDetail |
| `SIMULATE_TIMEOUT` | sleeps 4s (checks call cancellation; persists nothing if the caller gave up) | `DEADLINE_EXCEEDED` after 2s | `504` ProblemDetail |
| `SIMULATE_UNAVAILABLE` | returns `UNAVAILABLE` "Simulated downstream payment processor outage" | retried, 3 attempts, then `UNAVAILABLE` | `503` ProblemDetail, `attempts: 3` |

Invalid gRPC arguments map to `400`, anything else to `502`. Every ProblemDetail carries `orderId`, `orderStatus`,
`grpcStatus`, `attempts` and `latencyMs`; validation errors carry an `errors` list of `{field, message}`.

### Design notes

- **Idempotency**: `payments.idempotency_key` (= order id) is `UNIQUE`. A replay returns the stored payment, even in a
  fault mode; a concurrent duplicate that loses the insert race re-reads the winner (`service/PaymentProcessor`).
- **Retries** are done by grpc-java from a service config (`config/PaymentGrpcConfig`), not by application code:
  `maxAttempts 3`, backoff 200ms ×2 up to 1s, only on `UNAVAILABLE`. The 2s deadline spans all attempts.
  `PaymentGrpcClient` counts attempts with a `ClientStreamTracer`; `payment-service` logs `grpc-previous-rpc-attempts`.
- **Load balancing**: gRPC keeps one long-lived HTTP/2 connection, so a normal ClusterIP Service (L4) pins every call
  to one pod. The chart makes the payment Service headless (`clusterIP: None`) and the client uses
  `dns:///…:9090` + `round_robin`, so calls spread over all pod IPs.
- **Tracing**: Micrometer Tracing with the OTel bridge; the gRPC starter registers observation interceptors, so a
  `traceparent` sent by the browser shows up as the same `traceId` in both services' logs. No exporter is configured.

## Package layout

Both services use the same layered packages under their base package (`com.example.order`, `com.example.payment`):

| Package | order-service | payment-service |
|---|---|---|
| root | `OrderServiceApplication` | `PaymentServiceApplication` |
| `config` | `AppProperties`, `ClockConfig`, `WebConfig` (CORS), `PaymentGrpcConfig` (channel + retry service config) | `AppProperties`, `ClockConfig` |
| `controller` / `grpc` | `controller/OrderController` (REST) | `grpc/PaymentGrpcService`, `grpc/RetryAttemptLoggingInterceptor` |
| `dto` | `CreateOrderRequest`, `OrderResponse`, `OrderItemDto`, `SimulationMode` | `PaymentCommand` |
| `service` | `OrderService`, `PaymentGrpcClient`, `PaymentOutcome` | `PaymentProcessor` |
| `repository` | `OrderRepository` | `PaymentRepository` |
| `model` | `Order`, `OrderItem`, `OrderStatus` | `Payment`, `PaymentStatus` |
| `exceptions` | `GlobalExceptionHandler`, `OrderNotFoundException`, `InvalidOrderException`, `PaymentProcessingException`, `PaymentCallException` | none (gRPC errors are `Status` values, mapped in `grpc/`) |

Tests mirror the main packages.

## Run with Docker Compose

```bash
cd rest-grpc-communication
docker compose up --build -d        # postgres (host 5433), payment-service, order-service, frontend-ui
open http://localhost:5177
docker compose logs -f order-service payment-service
docker compose down -v              # -v also drops the Postgres volume
```

Try it from the shell:

```bash
curl -s -i localhost:8094/api/v1/orders -H 'Content-Type: application/json' -d '{
  "userId":"u-1001","items":[{"productId":"p-1","quantity":2,"unitPrice":19.99}],
  "totalAmount":39.98,"currency":"USD","paymentMethodToken":"tok_visa_4242",
  "simulationMode":"SIMULATE_UNAVAILABLE"}'
curl -s 'localhost:8094/api/v1/orders?userId=u-1001'
grpcurl -plaintext localhost:9090 list            # reflection is enabled on payment-service
```

## Run locally (without containers for the apps)

Needs JDK 21 (`export JAVA_HOME=$(/usr/libexec/java_home -v 21)`) and Postgres on 5433 with both databases:

```bash
docker compose up -d postgres
./gradlew :payment-service:bootRun     # gRPC 9090, actuator 8082
./gradlew :order-service:bootRun       # REST 8094, calls dns:///localhost:9090
cd frontend-ui && npm install && npm run dev   # http://localhost:5177, proxies /api to 8094
```

## Tests

```bash
./gradlew build                          # all backend tests (Testcontainers needs Docker)
./gradlew :order-service:test --tests '*PaymentGrpcClientTest'
cd frontend-ui && npm test && npm run build
```

- `payment-service`: `PaymentGrpcServiceTest` (in-process gRPC server, every simulation mode, validation, replay),
  `PaymentProcessorIT` (`@DataJpaTest` + Testcontainers Postgres: Flyway migration, idempotency, unique constraint).
- `order-service`: `PaymentGrpcClientTest` (real channel + production retry config over in-process transport: retry then
  success, retries exhausted, deadline, no retry on `INVALID_ARGUMENT`), `OrderControllerTest` (`@WebMvcTest`,
  ProblemDetail shapes), `OrderServiceIT` (Spring Boot + Testcontainers Postgres, order state transitions).
- `frontend-ui`: Vitest + React Testing Library (user switch, cart, payment outcome selector payload, error banner).

## Kubernetes (Helm)

```bash
docker compose build                                  # rest-grpc/{frontend-ui,order-service,payment-service}:latest
kind load docker-image rest-grpc/frontend-ui:latest rest-grpc/order-service:latest rest-grpc/payment-service:latest
helm install rgc helm/rest-grpc-communication -f helm/rest-grpc-communication/values-local.yaml
kubectl port-forward svc/rgc-rest-grpc-communication-frontend-ui 5177:80
```

The chart deploys Deployments, Services, ConfigMaps, HPAs (off in `values-local.yaml`), a Secret for DB credentials,
and a Postgres StatefulSet (`postgresql.enabled`; set it to `false` and fill `externalDatabase.*` for an external DB).
Probes use `/actuator/health/liveness` and `/readiness` (payment-service on 8082). The default
`postgresql.auth.password` in `values.yaml` is a placeholder; override it (or use `externalDatabase.existingSecret`).

Lint without a local helm install:

```bash
docker run --rm -v "$PWD/helm:/apps" -w /apps alpine/helm:3.16.3 lint rest-grpc-communication -f rest-grpc-communication/values-local.yaml
```

## Notes

- The Java build stage in the Dockerfiles uses `eclipse-temurin:21-jdk` (glibc) instead of `-alpine`: the `protoc`
  and `protoc-gen-grpc-java` binaries the Gradle protobuf plugin downloads crash on musl. Runtime images are
  `eclipse-temurin:21-jre-alpine`, non-root (uid 10001).
- Postgres is published on host port 5433 so it does not clash with other demos using 5432.
