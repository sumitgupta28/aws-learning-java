# Rate Limiter Backend

Spring Cloud Gateway with Redis-backed distributed rate limiting. This backend routes `/api/**` to `order-service`.

A reactive Spring Boot 3 API gateway using Spring Cloud Gateway and Redis for distributed `X-User-Id` rate limiting.

This service is the gateway half of the [rate-limiter parent module](../README.md). It solves the problem of enforcing one shared request budget across gateway instances before forwarding traffic to the deliberately simple order service.

## Purpose and decision

A Redis-backed token bucket is used instead of an in-memory counter, which would create one independent limit per replica, or a strict fixed window, which can permit boundary bursts. Spring Cloud Gateway's built-in Lua implementation provides an atomic consume/replenish decision and lets this service remain responsible only for edge routing and rate limiting. See the parent README for Redis startup and the downstream application's role.

```mermaid
flowchart LR
    C[Client] -->|X-User-Id or JWT sub| G[Gateway replicas]
    G -->|Redis master writes| PM[Redis primary]
    G -->|Replica-preferred reads| PR[Redis replica]
    PM -->|Replication| PR
    G -->|Proxied request| S[Downstream service]
    ADM[Redis Insight] --> PM
    ADM --> PR
```

## Rate limiting algorithm

This module implements a **distributed Token Bucket** algorithm using Spring Cloud Gateway’s built-in Redis `RequestRateLimiter`.

The Redis Lua implementation maintains one bucket per resolved key and atomically replenishes and consumes tokens. The configured values have the following behavior:

- `replenishRate: 10` — adds 10 tokens per second.
- `burstCapacity: 20` — allows at most 20 tokens to accumulate, permitting bursts of up to 20 requests when the bucket is full.
- `requestedTokens: 1` — consumes one token for each proxied request.
- When no token is available, Redis returns denied and the gateway responds with HTTP `429 Too Many Requests`.

This is not a fixed-window or sliding-window counter. Redis shared state lets multiple horizontally scaled gateway instances consume the same bucket for one user/IP key.

The bucket key is resolved in this order:

1. `X-User-Id` header
2. JWT `sub` claim from `Authorization: Bearer ...`
3. Client IP address

Defaults:

- replenish rate: `10` tokens/second
- burst capacity: `20` tokens
- requested tokens: `1`

Lettuce uses a static Redis master/replica configuration. Writes are sent to `redis-primary`; reads prefer `redis-replicas` and fall back to the primary if a replica is unavailable.

Denied requests return HTTP `429` with:

```json
{
  "timestamp": "2026-12-08T16:00:00Z",
  "status": 429,
  "error": "Too Many Requests",
  "message": "Rate limit exceeded. Retry after the token bucket replenishes.",
  "path": "/api/orders"
}
```

Rate-limit headers are also returned:

```text
X-RateLimit-Remaining
X-RateLimit-Replenish-Rate
X-RateLimit-Burst-Capacity
```

## Build and run

```bash
cd spring-cloud-gateway-rate-limiter/rate-limiter-backend
./gradlew clean test bootJar
./gradlew bootRun
```

The gateway listens on port `8080`. Route requests to `/api/**`; the default downstream URI is `http://localhost:8097` and is configurable with `DOWNSTREAM_SERVICE_URI`.

Example:

```bash
curl -i http://localhost:8080/api/orders \
  -H 'X-User-Id: customer-42'
```

Health probes:

```bash
curl http://localhost:8080/actuator/health/liveness
curl http://localhost:8080/actuator/health/readiness
```

## Docker

```bash
cd spring-cloud-gateway-rate-limiter/rate-limiter-backend
docker build -t rate-limiter-backend:latest .
docker run --rm -p 8080:8080 \
  -e DOWNSTREAM_SERVICE_URI=http://host.docker.internal:8097\
  -e REDIS_PRIMARY_HOST=host.docker.internal \
  -e REDIS_REPLICA_HOST=host.docker.internal \
  -e REDIS_PASSWORD=gateway-secret \
  rate-limiter-backend:latest
```

## Helm / Kubernetes

The Kubernetes deployment is packaged as a Helm chart:

```bash
cd spring-cloud-gateway-rate-limiter/rate-limiter-backend
helm lint helm/rate-limiter-backend
helm upgrade --install rate-limiter-backend helm/rate-limiter-backend \
  --namespace gateway --create-namespace
kubectl rollout status deployment/rate-limiter-backend -n gateway
kubectl get pods,svc,pvc -n gateway
```

Override Redis password and topology values with a private values file:

```bash
helm upgrade --install rate-limiter-backend helm/rate-limiter-backend \
  --namespace gateway --create-namespace \
  --set redis.password='replace-with-a-real-secret' \
  --set gateway.downstreamUri='http://order-service:8097'
```

For production secrets, use a Secret-manager/Helm-secret workflow rather than committing passwords in `values.yaml`.

## Helm uninstall

Remove the gateway, order service, Redis workloads, Redis Insight, and release-owned resources:

```bash
helm uninstall rate-limiter-backend --namespace gateway --wait --timeout 5m
```

Delete persistent data explicitly; Helm StatefulSet volume claim templates and Redis Insight PVCs may be retained:

```bash
kubectl delete pvc --namespace gateway \
  -l app.kubernetes.io/instance=rate-limiter-backend

kubectl delete pvc redis-insight-data --namespace gateway --ignore-not-found
kubectl delete pvc -l app=redis --namespace gateway --ignore-not-found
```

Remove the namespace after confirming no other releases use it:

```bash
kubectl delete namespace gateway --wait=true --timeout=5m
```

Check that no release or workload remains:

```bash
helm list --namespace gateway
kubectl get all,pvc -n gateway
```

Replace `gateway-secret` before deployment. Do not commit production Redis passwords to source control.

Port-forward Redis Insight:

```bash
kubectl port-forward service/redis-insight 5540:5540 -n gateway
```

Open http://localhost:5540. Redis Insight runs in Kubernetes, so add connections using Kubernetes DNS names:

- Primary: `redis-primary:6379`
- Replica: `redis-replicas:6379`
- Password: value from `gateway-secret`

Port-forward the gateway:

```bash
kubectl port-forward service/rate-limiter-backend 8080:80 -n gateway
```

Test distributed limiting:

```bash
cd ../..
./simulate-429.sh
```

The script prints HTTP status, remaining tokens, replenish/burst limits, the first `429` response body, and rate-limit headers. It accepts `GATEWAY_URL`, `PATH_TO_CALL`, `USER_ID`, `REQUEST_COUNT`, and `DELAY_SECONDS` environment variables.

## Redis topology and failover

The manifests start two Redis StatefulSet workloads: one primary and one replica. The gateway's static master/replica Lettuce configuration supports replica-preferred reads and primary writes.

For automatic primary promotion, add Redis Sentinel or use a managed Redis service. Kubernetes restarting the primary pod alone does not promote the replica. Before failover, update `redis-primary` routing to the promoted pod or configure Sentinel endpoints and Lettuce Sentinel configuration.
