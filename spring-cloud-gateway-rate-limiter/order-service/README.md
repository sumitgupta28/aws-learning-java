# Order Service

Downstream Spring Boot REST service used by `rate-limiter-backend`.

## Run

```bash
cd spring-cloud-gateway-rate-limiter/order-service
./gradlew bootRun
```

## Logging

Controller events are logged at `INFO`; package debug logging is enabled through `application.yml`.

Restart the service after changing `@Slf4j` or controller code so the running JVM reloads the new class.

```bash
./gradlew bootRun
```

## API

```bash
curl http://localhost:8097/api/orders

curl -X POST http://localhost:8097/api/orders \
  -H 'Content-Type: application/json' \
  -d '{"customerName":"Alice","item":"Laptop"}'
```
