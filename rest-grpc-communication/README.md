# rest-grpc-communication

Hybrid REST + gRPC microservices demo. The browser talks **REST** to `order-service`; `order-service` talks
**gRPC** to the internal `payment-service`. Both persist to their own PostgreSQL database through JPA + Flyway.
A **Payment Outcome Selector** in the UI makes `payment-service` approve, decline, time out or be unavailable,
so you can watch gRPC deadlines, retries and error translation to RFC 7807 happen.

## Decision: problem / alternatives / chosen approach

- **Problem:** A browser-facing order flow needs typed service-to-service contracts, clear deadlines, and meaningful
  translation of downstream failures without exposing gRPC transport details to clients.
- **Alternatives:** REST for both hops, direct database sharing, or application-managed retry and error mapping.
- **Chosen approach:** Keep REST at the browser boundary, call payment-service over protobuf/gRPC inside the cluster,
  apply channel-level deadlines and retries, and map gRPC outcomes to RFC 7807 responses.

```mermaid
flowchart LR
    UI[React UI] -->|HTTP REST| ORD[Order service]
    ORD --> ODB[(order_db)]
    ORD -->|gRPC over HTTP/2<br/>2s deadline and retries| PAY[Payment service]
    PAY --> PDB[(payment_db)]
```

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

### Accessing the UI

The local values file exposes the frontend as a `NodePort` on port `30577`. If NodePort access is available for your
Docker Desktop or local Kubernetes setup, open:

```text
http://localhost:30577
```

The frontend can also be accessed through `kubectl port-forward`, which does not require a NodePort:

```bash
kubectl port-forward -n default svc/rgc-rest-grpc-communication-frontend-ui 5177:80
```

Then open:

```text
http://localhost:5177
```

Verify that the frontend service is available and inspect its endpoint:

```bash
kubectl get svc rgc-rest-grpc-communication-frontend-ui -n default
kubectl get endpoints rgc-rest-grpc-communication-frontend-ui -n default
kubectl get pods -n default -l app.kubernetes.io/component=frontend-ui
```

### Running multiple payment-service instances

`values.yaml` already runs 2 payment-service pods (`replicaCount: 2`, HPA 2 to 6). `values-local.yaml` drops this to 1
with autoscaling off. To run 2 pods locally, override the replica count (use `--set` or edit the values file rather
than `kubectl scale`, which the next `helm upgrade` would revert):

```bash
helm upgrade --install rgc helm/rest-grpc-communication -f helm/rest-grpc-communication/values-local.yaml \
  --set paymentService.replicaCount=2
```

Calls are spread across the pods by gRPC client-side load balancing: the payment Service is headless, so DNS returns
every ready pod IP, and order-service dials `dns:///…:9090` with `round_robin`, keeping one sub-channel per pod.

Catch: the client re-resolves DNS only when a connection drops, and no server-side max connection age is set. A
payment pod that starts after order-service is already running may receive no traffic until order-service reconnects:

```bash
kubectl rollout restart deploy/rgc-rest-grpc-communication-order-service
```

Verify that both pods serve calls by placing a few orders and watching the logs:

```bash
kubectl logs -l app.kubernetes.io/component=payment-service --prefix -f
```

Both pods share the same `payment_db`, so scaling out needs no other changes.

### Debugging pods

Set the namespace once if you are not using the default namespace:

```bash
export NS=default
```

Check the release, workloads, pods, services, and recent events:

```bash
helm list -n "$NS"
helm status rgc -n "$NS"
helm get values rgc -n "$NS"
kubectl get all -n "$NS"
kubectl get pods -n "$NS" -w
kubectl get events -n "$NS" --sort-by=.lastTimestamp
kubectl get svc,endpoints,pvc -n "$NS"
```

If a pod is pending or restarting, inspect its description and container state:

```bash
kubectl get pods -n "$NS"
kubectl describe pod <pod-name> -n "$NS"
kubectl get pod <pod-name> -n "$NS" -o yaml
```

View logs for a component. Add `-f` to follow logs; use `--previous` for logs from a crashed container:

```bash
kubectl logs -n "$NS" -l app.kubernetes.io/component=order-service --prefix -f
kubectl logs -n "$NS" -l app.kubernetes.io/component=payment-service --prefix -f
kubectl logs -n "$NS" -l app.kubernetes.io/component=frontend-ui --prefix -f
kubectl logs -n "$NS" -l app.kubernetes.io/component=postgresql --prefix -f
kubectl logs -n "$NS" <pod-name> --previous
```

Open a shell or run commands inside a pod:

```bash
kubectl exec -it -n "$NS" <pod-name> -- sh
kubectl exec -n "$NS" <order-pod-name> -- env
kubectl exec -n "$NS" <payment-pod-name> -- curl -fsS http://localhost:8082/actuator/health
kubectl exec -n "$NS" <postgres-pod-name> -- pg_isready
kubectl exec -n "$NS" <postgres-pod-name> -- psql -U app -d order_db -c '\dt'
```

Check readiness, health, rollout status, and rendered Kubernetes resources:

```bash
kubectl get deployments,statefulsets,hpa -n "$NS"
kubectl rollout status deployment/rgc-rest-grpc-communication-order-service -n "$NS"
kubectl rollout status deployment/rgc-rest-grpc-communication-payment-service -n "$NS"
kubectl rollout status deployment/rgc-rest-grpc-communication-frontend-ui -n "$NS"
helm get manifest rgc -n "$NS"
helm template rgc helm/rest-grpc-communication -f helm/rest-grpc-communication/values-local.yaml
```

Restart a deployment after changing an image or gRPC DNS connection state:

```bash
kubectl rollout restart deployment/rgc-rest-grpc-communication-order-service -n "$NS"
kubectl rollout restart deployment/rgc-rest-grpc-communication-payment-service -n "$NS"
kubectl rollout restart deployment/rgc-rest-grpc-communication-frontend-ui -n "$NS"
```

To debug database-to-service connectivity or DNS from inside Kubernetes:

```bash
kubectl run rgc-debug --rm -it --restart=Never --image=busybox:1.36 -n "$NS" -- sh
# nslookup rgc-rest-grpc-communication-postgresql
# nc -vz rgc-rest-grpc-communication-postgresql 5432
# nslookup rgc-rest-grpc-communication-payment-service
# nc -vz rgc-rest-grpc-communication-payment-service 9090
```

For an HTTP 404 or 502, forward the service locally and compare pod/service behavior:

```bash
kubectl port-forward -n "$NS" svc/rgc-rest-grpc-communication-order-service 8094:8080
kubectl port-forward -n "$NS" svc/rgc-rest-grpc-communication-payment-service 8082:8082
kubectl port-forward -n "$NS" svc/rgc-rest-grpc-communication-postgresql 5433:5432
```

Lint without a local helm install:

```bash
docker run --rm -v "$PWD/helm:/apps" -w /apps alpine/helm:3.16.3 lint rest-grpc-communication -f rest-grpc-communication/values-local.yaml
```

## Notes

- The Java build stage in the Dockerfiles uses `eclipse-temurin:21-jdk` (glibc) instead of `-alpine`: the `protoc`
  and `protoc-gen-grpc-java` binaries the Gradle protobuf plugin downloads crash on musl. Runtime images are
  `eclipse-temurin:21-jre-alpine`, non-root (uid 10001).
- Postgres is published on host port 5433 so it does not clash with other demos using 5432.
