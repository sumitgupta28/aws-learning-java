# Changelog

- Documented the Redis-backed distributed Token Bucket algorithm, replenishment, burst capacity, and key resolution behavior.


## Unreleased

- Added Spring Cloud Gateway reactive API gateway.
- Added Redis-backed distributed UserId rate limiting.
- Added standardized HTTP 429 JSON responses and rate-limit headers.
- Added Actuator probes, graceful shutdown, Dockerfile, and Kubernetes manifests.
- Added Redis primary/replica StatefulSets and Redis Insight persistent deployment.
- Packaged all Kubernetes resources as a Helm chart with configurable values.
- Added executable Bash script for visualizing distributed rate-limit `429` responses
- Documented Helm uninstall, persistent PVC cleanup, namespace removal, and verification commands.
