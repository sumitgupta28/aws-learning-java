# Kubernetes Probes

Spring Boot 4.2.1 demonstration of Kubernetes startup, readiness, and liveness probes with PostgreSQL, Flyway,
Actuator, and console logging for every `/actuator/**` request.

## Decision

**Problem:** A database outage should remove a pod from Service traffic without causing a liveness restart loop.

**Alternatives:** One health endpoint for every probe, TCP probes, or database checks in liveness.

**Chosen approach:** Liveness includes only `livenessState`; readiness includes `readinessState`, PostgreSQL, and a
pod-local simulated dependency. A servlet `OncePerRequestFilter` observes the final Actuator response.

## Architecture

```mermaid
flowchart LR
    Client --> App[Spring Boot application]
    Kubelet -->|startup and liveness| Liveness["/actuator/health/liveness"]
    Kubelet -->|readiness| Readiness["/actuator/health/readiness"]
    App --> Liveness
    App --> Readiness
    Readiness --> DB[(PostgreSQL 16)]
    Readiness --> Dependency[Simulated dependency]
    App -->|Actuator request log| Console[stdout]
```

| Path | Purpose | Contributors |
|---|---|---|
| `/actuator/health` | Aggregate health | Spring Boot aggregate |
| `/actuator/health/liveness` | Process liveness and startup | `livenessState` |
| `/actuator/health/readiness` | Traffic readiness | `readinessState`, `db`, `simulatedDependency` |

Spring Boot 4 enables Kubernetes probe health endpoints by default. The configuration sets
`management.endpoint.health.probes.enabled: true` explicitly to preserve that intent.

### Kafka and message queue readiness

Kafka or another message queue can be treated as a readiness dependency by adding its verified health-contributor
name to the readiness group. For example, after confirming that a contributor named `kafka` is available:

```yaml
management:
  endpoint:
    health:
      group:
        readiness:
          include: readinessState,db,simulatedDependency,kafka
```

The result is the same as for PostgreSQL: if Kafka is `DOWN`, the readiness endpoint reports `DOWN` with HTTP 503
and Kubernetes removes the pod from Service traffic. Kafka should normally remain outside the liveness group;
broker outages must not cause every application container to restart.

Verify the actual contributor name because it depends on the messaging library and Spring Boot modules:

```bash
curl http://localhost:8080/actuator/health
```

If no suitable contributor is auto-configured, implement a custom Spring Boot 4 `HealthIndicator` named for the
dependency, for example `@Component("kafka")`, and return `Health.up()` or `Health.down()` from a bounded broker
metadata/admin check.

Kafka and MQ health checks should follow these rules:

- Use short client and metadata timeouts, for example 1–2 seconds, so a probe cannot consume its full request period.
- Prefer a broker metadata or authenticated admin operation over a basic TCP check.
- Do not create topics, send business messages, or consume messages from the health check.
- Verify the same authentication and authorization configuration used by application traffic.
- Avoid caching a healthy result longer than the broker failure detection window required by the service.
- Keep the dependency in readiness only when the service cannot serve its expected workload without it. A service
  that can safely degrade should report degraded behavior explicitly rather than incorrectly becoming unavailable.
- Apply the same pattern to RabbitMQ, ActiveMQ, IBM MQ, or another broker by using its supported contributor or
  implementing a broker-specific custom contributor.

Multiple required dependencies can be combined in one group:

```yaml
readiness:
  include: readinessState,db,kafka,rabbitmq,customMq
```

Adding the contributor name is not sufficient evidence that it works. Verify the configured health payload and
HTTP status during both normal operation and an actual broker outage.

## Project layout

| Path | Purpose |
|---|---|
| `backend-service/src/main/java/.../controller` | REST controllers |
| `backend-service/src/main/java/.../service` | Business services and custom health indicator |
| `backend-service/src/main/java/.../dto` | Immutable request/response records |
| `backend-service/src/main/java/.../repository` | Spring Data repository |
| `backend-service/src/main/java/.../model` | JPA model and domain state |
| `backend-service/src/main/java/.../exceptions` | API errors and global advice |
| `backend-service/src/main/java/.../config` | Actuator request logging filter |
| `backend-service/src/main/resources/db/migration` | Flyway migrations |
| `backend-service/k8s/deployment.yaml` | Application Deployment, probes, and Service |
| `backend-service/k8s/postgresql.yaml` | Demo PostgreSQL Deployment, Service, and persistent volume |
| `docs/` | Phase 0 requirements, design, architecture, flow, and C4 diagrams |

## Prerequisites

- Java 21
- Docker with Docker Compose
- Gradle is optional because the included wrapper is used
- `kubectl` and a reachable cluster for Kubernetes verification

## Configuration

| Variable | Local default | Purpose |
|---|---|---|
| `DB_URL` | `jdbc:postgresql://localhost:5432/kubernetes_probes` | JDBC URL |
| `DB_USERNAME` | `kubernetes` | Database username |
| `DB_PASSWORD` | `kubernetes` | Database password |
| `SERVER_PORT` | `8080` | Application HTTP port |

To keep Actuator on a separate management port, uncomment `management.server.port: 8081` in
`backend-service/src/main/resources/application.yml` and change Kubernetes `httpGet.port` to the management port.

## Run locally

From `kubernetes-probs/backend-service`:

```bash
docker compose up -d postgres
docker compose ps
./gradlew clean test bootJar
./gradlew bootRun
```

The PostgreSQL health check may need a few seconds. Flyway applies `V1__init.sql` during application startup and
validates the `probe_records` table.

## Verify APIs and probes

In another terminal:

```bash
curl --fail http://localhost:8080/api/hello
curl -i http://localhost:8080/actuator/health
curl -i http://localhost:8080/actuator/health/liveness
curl -i http://localhost:8080/actuator/health/readiness
```

Expected healthy responses are HTTP 200. Every request to an Actuator path produces a console line like:

```text
ACTUATOR_REQUEST timestamp=... method=GET uri=/actuator/health/readiness status=200 durationMs=...
```

The console timestamp and logging level prefix are supplied by the configured console pattern.

### Simulate downstream failure

```bash
curl -i -X PUT http://localhost:8080/api/demo/dependency \
  -H 'Content-Type: application/json' \
  -d '{"state":"DOWN"}'

curl -i http://localhost:8080/actuator/health/readiness
curl -i http://localhost:8080/actuator/health/liveness
```

Readiness returns HTTP 503 while liveness remains HTTP 200. The readiness request is logged at `WARN`; liveness
requests are logged at `INFO`.

Restore readiness:

```bash
curl -i -X PUT http://localhost:8080/api/demo/dependency \
  -H 'Content-Type: application/json' \
  -d '{"state":"UP"}'
```

### Simulate a PostgreSQL outage

```bash
docker compose stop postgres
curl -i http://localhost:8080/actuator/health/readiness
curl -i http://localhost:8080/actuator/health/liveness
docker compose start postgres
```

Readiness becomes HTTP 503 because the `db` contributor is down. Liveness remains HTTP 200, and the application does
not restart merely because PostgreSQL is temporarily unavailable.

## Container and Kubernetes deployment

Run these commands from `kubernetes-probs/backend-service`. Build and load the image into the cluster using its
supported local-image mechanism:

```bash
docker build -t kubernetes-probs:0.0.1 .
```

Create the database Secret before applying the Deployment. Replace the example URL and values with cluster-specific
credentials:

```bash
kubectl create secret generic kubernetes-probs-db \
  --from-literal=DB_URL='jdbc:postgresql://postgresql:5432/kubernetes_probes' \
  --from-literal=DB_USERNAME='kubernetes_probes' \
  --from-literal=DB_PASSWORD='kubernetes_probes'

kubectl apply -f k8s/postgresql.yaml
kubectl apply -f k8s/deployment.yaml
```

The application uses an init container to wait for the `postgresql` Service before Spring Boot and Flyway start.
Without a database Service, startup fails with `UnknownHostException: postgresql`; the application exits, Kubernetes
enters `CrashLoopBackOff`, and the startup probe reports connection refused because port 8080 is no longer listening.
Increasing `startupProbe.failureThreshold` does not fix an absent or misnamed database Service.

Wait for PostgreSQL before checking the application:

```bash
kubectl rollout status deployment/postgresql
kubectl get pods,svc -l app=kubernetes-probs-postgresql
kubectl rollout status deployment/kubernetes-probs
```

For multiple replicas, the simulated dependency toggle is pod-local. Port-forward to a specific pod to verify one
replica; in a real system the health indicator would evaluate an actual shared dependency.

```bash
kubectl get pods -l app=kubernetes-probs -w
kubectl describe pod -l app=kubernetes-probs
kubectl logs -l app=kubernetes-probs --all-containers=true --previous --tail=200
kubectl logs -l app=kubernetes-probs --all-containers=true --prefix=true -f
kubectl get events --sort-by=.metadata.creationTimestamp
kubectl get deployment kubernetes-probs
kubectl rollout status deployment/kubernetes-probs
```

Inspect readiness failures and probe failures:

```bash
kubectl describe deployment kubernetes-probs
kubectl get pods -l app=kubernetes-probs -o wide
kubectl logs -l app=kubernetes-probs --since=10m | grep ACTUATOR_REQUEST
```

To exercise one pod directly:

```bash
POD=$(kubectl get pod -l app=kubernetes-probs -o jsonpath='{.items[0].metadata.name}')
kubectl port-forward "pod/${POD}" 8080:8080
curl -i http://localhost:8080/actuator/health/readiness
```

## Clean local Docker state and restart

Run these commands from `kubernetes-probs/backend-service`. The first command removes the project's containers,
network, and named PostgreSQL data volume. It permanently deletes locally stored database rows, so do not use it on
a database whose data must be retained.

```bash
docker compose down -v
docker image rm kubernetes-probs:0.0.1
docker compose up -d postgres
```

The remove-image command may report that the image does not exist on a completely fresh machine; that is safe.
Omitting `-v` from `docker compose down` retains the PostgreSQL data volume. To preview the project resources before
removing anything:

```bash
docker compose ps -a
docker compose config --volumes
docker image ls kubernetes-probs:0.0.1
```

This reset is scoped to the `kubernetes-probs` Compose project. It does not run Docker's global prune commands and
does not remove unrelated containers, volumes, images, or networks.

After PostgreSQL is healthy, restart the application:

```bash
./gradlew bootRun
```

For the local Kubernetes demo, remove and recreate only this project's workloads:

```bash
kubectl delete -f k8s/deployment.yaml
kubectl delete -f k8s/postgresql.yaml
kubectl delete secret kubernetes-probs-db
```

Deleting `k8s/postgresql.yaml` also deletes the project PVC and its database data. Recreate the Secret before applying
the manifests again, as shown in the deployment section.

## Port conflicts

If port 5432 is already occupied, stop the conflicting process or edit the host-side Compose port mapping. The
application JDBC URL must match that host port. If port 8080 is occupied, set `SERVER_PORT` before starting Gradle.

## Known gaps

- The dependency indicator is an in-memory demonstration and resets on restart.
- Production should set `show-details: when_authorized`, restrict Actuator network access, and manage credentials and
  database TLS with cluster policy.
- The cluster demo expects the included PostgreSQL Service or an equivalent externally managed Service, plus the
  `kubernetes-probs-db` Secret.
- Probe details are logged to console; retention and central log collection are deployment concerns.
