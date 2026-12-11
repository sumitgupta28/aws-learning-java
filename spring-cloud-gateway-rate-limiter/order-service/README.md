# Order service

This Spring Boot 3.5 / Java 21 service is the downstream application for the [rate-limiter parent module](../README.md). It provides a deliberately simple `/api/orders` workload so gateway routing and Redis-backed throttling can be observed independently of domain complexity.

```mermaid
flowchart LR
    Client -->|GET or POST /api/orders| Gateway[Rate-limiter gateway]
    Gateway --> Service[Order service :8097]
    Service --> Store[(In-memory order list)]
```

## Purpose and decision

Orders are held in memory and controller events are logged at `INFO`; package debug logging comes from `application.yml`. Alternative: a database would add persistence and failure modes that are irrelevant to the token-bucket experiment. Use the gateway for rate-limit testing and call this service directly only to verify the downstream route.

```bash
cd spring-cloud-gateway-rate-limiter/order-service
./gradlew bootRun
```

Restart the JVM after changing `@Slf4j` or controller code. Direct API checks:

```bash
curl http://localhost:8097/api/orders

curl -X POST http://localhost:8097/api/orders \
  -H 'Content-Type: application/json' \
  -d '{"customerName":"Alice","item":"Laptop"}'
```
