# Spring Cloud Gateway Rate Limiter

This module contains two independent Spring Boot applications:

- `rate-limiter-backend/` – reactive Spring Cloud Gateway with Redis-backed distributed rate limiting
- `order-service/` – downstream REST service called through the gateway

## Decision: problem / alternatives / chosen approach

- **Problem:** Multiple gateway instances must enforce one user-level request budget without allowing a per-instance
  counter to be multiplied.
- **Alternatives:** In-memory counters, fixed windows with boundary bursts, or sliding-window logs.
- **Chosen approach:** Use Spring Cloud Gateway's Redis-backed token bucket, keyed by user or client identity, to share
  state across instances while allowing controlled bursts.

### Rate limiting algorithm

The gateway uses Spring Cloud Gateway’s Redis-backed **distributed Token Bucket** implementation. Each `X-User-Id`, JWT `sub`, or fallback IP address has a shared Redis bucket. It replenishes at 10 tokens/second, has a 20-token burst capacity, and consumes one token per request. This differs from fixed-window and sliding-window counters because traffic can burst up to the bucket capacity while replenishing continuously.

```mermaid
flowchart LR
    C[Client] -->|X-User-Id or JWT sub| G[Rate Limiter Gateway]
    G -->|Redis Lua token bucket| R[(Redis primary + replica)]
    G -->|/api/orders| O[Order Service :8097]
```

## Run locally

Start the Redis primary, replica, and Redis Insight:

```bash
cd spring-cloud-gateway-rate-limiter
docker compose up -d
docker compose ps
```

Open Redis Insight at http://localhost:5540. Redis Insight runs inside Docker Compose, so add these Docker-network connections:

- Primary host: `redis-primary`, port: `6379`
- Replica host: `redis-replica`, port: `6379`
- Password: `gateway-secret`

Do **not** use `127.0.0.1` inside Redis Insight—the container would refer to itself. Use `127.0.0.1:6379` and `127.0.0.1:6380` only from the macOS/Windows host or Redis CLI.

Verify Redis and replication:

```bash
docker compose exec redis-primary redis-cli -a gateway-secret --no-auth-warning ping
docker compose exec redis-primary redis-cli -a gateway-secret --no-auth-warning role
docker compose exec redis-replica redis-cli -a gateway-secret --no-auth-warning role
docker compose exec redis-primary redis-cli -a gateway-secret --no-auth-warning set gateway:local ready
docker compose exec redis-replica redis-cli -a gateway-secret --no-auth-warning get gateway:local
```

Verify Redis Insight can resolve both Docker service names:

```bash
docker compose exec redis-insight getent hosts redis-primary redis-replica
```

Then start the order service:

```bash
cd spring-cloud-gateway-rate-limiter/order-service
./gradlew bootRun
```

Start the gateway in another terminal:

```bash
cd spring-cloud-gateway-rate-limiter/rate-limiter-backend
./gradlew bootRun
```

Test through the gateway:

```bash
curl -i http://localhost:8080/api/orders -H 'X-User-Id: customer-42'
```

Simulate burst traffic and capture the first `429 Too Many Requests` response:

```bash
cd spring-cloud-gateway-rate-limiter
./simulate-429.sh
```

Override the target or request count:

```bash
GATEWAY_URL=http://localhost:8080 \
USER_ID=customer-429-demo \
REQUEST_COUNT=40 \
DELAY_SECONDS=0.02 \
./simulate-429.sh
```

Direct order-service test:

```bash
curl -i http://localhost:8097/api/orders
```

Stop the local infrastructure:

```bash
cd spring-cloud-gateway-rate-limiter
docker compose down -v
```

## Helm deployment

```bash
cd spring-cloud-gateway-rate-limiter/rate-limiter-backend
helm lint helm/rate-limiter-backend
helm upgrade --install gateway helm/rate-limiter-backend --namespace gateway --create-namespace
```

## Helm uninstall

```bash
helm uninstall gateway --namespace gateway --wait --timeout 5m
kubectl delete pvc -l app.kubernetes.io/instance=gateway --namespace gateway --ignore-not-found
kubectl delete pvc redis-insight-data --namespace gateway --ignore-not-found
kubectl delete namespace gateway --wait=true --timeout=5m
```

Verify cleanup:

```bash
helm list --namespace gateway
kubectl get all,pvc -n gateway
```
