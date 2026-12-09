# Changelog

## Local infrastructure

- Added Docker Compose Redis primary, replica, and Redis Insight services.
- Corrected Redis Insight host guidance: use Docker service names inside Redis Insight, and localhost only from the host
- Added host defaults for local Redis connection and replica port `6380`.

## Services

- Added `rate-limiter-backend` Spring Cloud Gateway module.
- Added downstream `order-service` module.
- Added Helm chart for Redis topology and Redis Insight.
