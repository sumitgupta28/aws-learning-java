# Spring Boot Redis with Redis Sentinel

A simple Spring Boot 3 REST service that stores and retrieves values through Redis Sentinel.

The Docker Compose stack contains:

- one Redis master
- two Redis replicas
- three Redis Sentinel processes
- PostgreSQL
- a Spring Boot REST application

Redis Sentinel monitors the Redis master and promotes a replica automatically if the master becomes unavailable. Spring Data Redis uses Sentinel discovery, so the application does not write the current master address into application code.

## Decision: problem / alternatives / chosen approach

- **Problem:** A cache must remain discoverable after the Redis primary fails, without hard-coding its current address.
- **Alternatives:** One standalone Redis node, application-level primary detection, or static replica configuration.
- **Chosen approach:** Run a Redis primary, two replicas, and three Sentinels; let Spring Data Redis discover the
  current primary through Sentinel and use PostgreSQL as the durable source for cached users.

```mermaid
flowchart LR
    API[Spring Boot REST service] <--> PG[(PostgreSQL)]
    API -->|Sentinel discovery| S[Redis Sentinels]
    S --> M[(Redis primary)]
    M --> R1[(Replica 1)]
    M --> R2[(Replica 2)]
    API --> M
```

## Ports

| Component | Container port | Host port |
|---|---:|---:|
| Spring REST service | 8095 | 8095 |
| PostgreSQL | 5432 | 5433 |
| Redis master | 6379 | 6379 |
| Redis replica 1 | 6379 | 6380 |
| Redis replica 2 | 6379 | 6381 |
| Sentinel 1 | 26379 | 26379 |
| Sentinel 2 | 26379 | 26380 |
| Sentinel 3 | 26379 | 26381 |

## Run with Docker Compose

This starts the full Redis topology and the Spring REST service inside the Compose network:

```bash
cd spring-redis-sentinel
docker compose up --build -d
docker compose ps
```

The REST service is activated with `SPRING_PROFILES_ACTIVE=sentinel`, so it resolves the master through the three
Sentinel containers instead of hard-coding a Redis address.

Open the health endpoint:

```bash
curl http://localhost:8095/actuator/health
```

Stop the stack:

```bash
docker compose down -v
```

The Compose file uses Redis Sentinel health checks and `depends_on: condition: service_healthy`. This prevents Spring from starting
before all three Sentinels accept connections. If an old Spring container has already exited due to a startup race, recreate
the stack:

```bash
docker compose down -v
docker compose up --build -d
docker compose ps
```

A connection refusal such as:

```text
Connection refused (connect failed): redis-sentinel-3/172.19.0.x:26379
```

usually means Lettuce attempted a connection while Sentinel 3 was still running its startup delay or before it began
accepting TCP connections. All three Sentinels should show `healthy` before the Spring container starts.

## REST API

Set a value without an expiry:

```bash
curl -i -X PUT http://localhost:8095/api/cache/user:1001 \
  -H 'Content-Type: application/json' \
  -d '{"value":"Sumit"}'
```

Set a value with a 60-second TTL:

```bash
curl -i -X PUT http://localhost:8095/api/cache/session:abc \
  -H 'Content-Type: application/json' \
  -d '{"value":"active","ttlSeconds":60}'
```

Read a value:

```bash
curl -i http://localhost:8095/api/cache/user:1001
curl -i http://localhost:8095/api/cache/session:abc
```

Delete a value:

```bash
curl -i -X DELETE http://localhost:8095/api/cache/user:1001
```

A missing key returns `404 Not Found`. Invalid TTL values return `400 Bad Request`.

## User CRUD with PostgreSQL and Redis

PostgreSQL is the source of truth. Redis caches a user under `user:<id>` for 10 minutes:

- `POST /api/users` writes PostgreSQL and replaces `user:<id>` in Redis.
- `GET /api/users/{id}` checks Redis first, falls back to PostgreSQL on a miss, then caches the database result.
- `PUT /api/users/{id}` updates PostgreSQL and replaces the Redis value.
- `DELETE /api/users/{id}` deletes the PostgreSQL row and evicts `user:<id>` from Redis.

Create a user:

```bash
curl -i -X POST http://localhost:8095/api/users \
  -H 'Content-Type: application/json' \
  -d '{"name":"Alice","email":"alice@example.com"}'
```

Get it from Redis on the second request:

```bash
curl -i http://localhost:8095/api/users/1
curl -i http://localhost:8095/api/users/1
```

The response contains `cached: true` for Redis hits and `cached: false` for a PostgreSQL cache miss that has just been
stored in Redis.

Update and delete:

```bash
curl -i -X PUT http://localhost:8095/api/users/1 \
  -H 'Content-Type: application/json' \
  -d '{"name":"Alice Smith","email":"alice.smith@example.com"}'

curl -i -X DELETE http://localhost:8095/api/users/1
```

Demonstrate a cache miss and cache refill:

```bash
# Create a user, remove its cache key, then get it again.
curl -X POST http://localhost:8095/api/users \
  -H 'Content-Type: application/json' \
  -d '{"name":"Bob","email":"bob@example.com"}'

docker compose exec redis-master redis-cli del user:2
curl http://localhost:8095/api/users/2   # cached: false, loaded from PostgreSQL
curl http://localhost:8095/api/users/2   # cached: true, loaded from Redis
```

Inspect PostgreSQL and Redis directly:

```bash
docker compose exec postgres psql -U user -d user_db -c 'TABLE app_user;' 
docker compose exec redis-master redis-cli get user:2
docker compose exec redis-master redis-cli ttl user:2
```

## Run locally with dependencies in Docker

Running the Spring process on the macOS/Windows host is not equivalent to running it in the Compose network.
Docker publishes Sentinels on localhost, but Sentinel returns the current master/replica address as a Docker service
name such as `redis-master`. That name is resolvable inside Docker Compose, not automatically by the host JVM.
The error `redis-master: nodename nor servname provided, or not known` means the host JVM cannot resolve the address
returned by Sentinel.

Use the Spring service from Docker Compose to demonstrate the complete Sentinel topology:

```bash
docker compose up --build -d
curl http://localhost:8095/actuator/health
```

To run Spring locally for non-Sentinel development, use the `local-direct` profile. This bypasses Sentinel and connects
directly to the host-published Redis master on `localhost:6379`:

```bash
docker compose up -d postgres redis-master
./gradlew bootRun --args='--spring.profiles.active=local-direct'
```

`local-direct` does not demonstrate failover or Sentinel discovery. Use Docker Compose without the profile to exercise
Sentinel failover.

### Profile summary

| Run mode | Spring profile | Redis configuration | Use case |
|---|---|---|---|
| Docker Compose | `sentinel` | Sentinel addresses `redis-sentinel-1/2/3:26379` | Full topology and failover demo |
| Host JVM | `local-direct` | `localhost:6379` | Local REST development without Sentinel discovery |
| Host JVM without a profile | none | `localhost:6379` | Direct Redis development |

The Docker service activates the profile automatically:

```yaml
environment:
  SPRING_PROFILES_ACTIVE: sentinel
```

For a host JVM, select the direct profile explicitly:

```bash
./gradlew bootRun --args='--spring.profiles.active=local-direct'
```

Do not use `--spring.profiles.active=sentinel` on a macOS or Windows host with the default Sentinel address list.
Sentinel discovery may return Docker-only names such as `redis-master`, which the host JVM cannot resolve. If you see:

```text
redis-master: nodename nor servname provided, or not known
```

then the application is mixing host and container networking. Either:

1. Run the Spring service in Docker Compose for Sentinel failover, or
2. Run Spring locally with `local-direct` and connect to host-published Redis at `localhost:6379`.

Do not map the Docker hostname directly to `/etc/hosts` unless you also understand that Sentinel replicas and promoted
masters may return different Docker IP addresses or service names. A local direct connection and a containerized Sentinel
connection are separate testing modes.

## Inspect Redis Sentinel

Find the current master:

```bash
docker compose exec redis-sentinel-1 redis-cli -p 26379 sentinel get-master-addr-by-name mymaster
```

List masters, replicas, and Sentinels:

```bash
docker compose exec redis-sentinel-1 redis-cli -p 26379 sentinel masters
docker compose exec redis-sentinel-1 redis-cli -p 26379 sentinel replicas mymaster
docker compose exec redis-sentinel-1 redis-cli -p 26379 sentinel sentinels mymaster
```

Use the Redis CLI to check a replica:

```bash
docker compose exec redis-master redis-cli role
docker compose exec redis-replica-1 redis-cli role
docker compose exec redis-replica-2 redis-cli role
```

## Demonstrate Sentinel failover

1. Start and set a value:

```bash
curl -X PUT http://localhost:8095/api/cache/failover-demo \
  -H 'Content-Type: application/json' \
  -d '{"value":"survives-failover"}'
```

2. Stop the current Redis master:

```bash
docker compose stop redis-master
```

3. Watch Sentinel choose a replica as the new master:

```bash
watch -n 1 'docker compose exec redis-sentinel-1 redis-cli -p 26379 sentinel get-master-addr-by-name mymaster'
```

4. The REST service should continue successfully because Lettuce discovers the new master through Sentinel:

```bash
curl http://localhost:8095/api/cache/failover-demo
curl http://localhost:8095/actuator/health
```

5. Restore the old master. Redis starts it as a replica under the new topology:

```bash
docker compose start redis-master
docker compose exec redis-master redis-cli role
```

## How it works

- `application.yml` defines the Sentinel master name and Sentinel addresses.
- Spring Boot creates a Lettuce Redis connection factory configured for Sentinel.
- `RedisCacheService` uses `StringRedisTemplate` for Redis operations.
- `CacheController` exposes PUT, GET, and DELETE REST operations.
- Docker Compose runs one master and two replicas; Sentinels monitor master health and elect a replacement.

Spring Data Redis does not need to know the data node's IP in advance. It asks Sentinel for the current address of `mymaster`, reconnects after failover, and sends writes to the promoted master.

## Build and test

```bash
./gradlew clean test
./gradlew bootJar
```

# String (or omit "type"):
```bash
curl -X PUT http://localhost:8095/api/cache/demo:string \
  -H "Content-Type: application/json" \
  -d '{"type": "STRING", "value": "hello redis", "ttlSeconds": 3600}'
```

# Hash:
```bash
curl -X PUT http://localhost:8095/api/cache/demo:hash \
  -H "Content-Type: application/json" \
  -d '{"type": "HASH", "value": {"name": "Alice", "role": "admin", "tier": "pro"}, "ttlSeconds": 3600}'
```

# List:

```bash
curl -X PUT http://localhost:8095/api/cache/demo-list:hash \
  -H "Content-Type: application/json" \
  -d '{"type": "LIST", "value": ["item1", "item2", "item3","item1"], "ttlSeconds": 3600}'
```


# Set (duplicates like "java" are automatically deduplicated by Redis):
```bash
curl -X PUT http://localhost:8095/api/cache/demo:set \
  -H "Content-Type: application/json" \
  -d '{"type": "SET", "value": ["java", "spring", "redis", "java"], "ttlSeconds": 3600}'
``` 
# Sorted Set (ZSet):
```bash
curl -X PUT http://localhost:8095/api/cache/demo:zset \
  -H "Content-Type: application/json" \
  -d '{"type": "ZSET", "value": [{"member": "alice", "score": 120.5}, {"member": "bob", "score": 95.0}], "ttlSeconds": 3600}'

```

# Stream:
```bash
curl -X PUT http://localhost:8095/api/cache/demo:stream \
  -H "Content-Type: application/json" \
  -d '{"type": "STREAM", "value": {"event": "order_created", "orderId": "ORD-901", "amount": "49.99"}, "ttlSeconds": 3600}'

```


# Read a value:
```bash
curl -i http://localhost:8095/api/cache/demo:string
curl -i http://localhost:8095/api/cache/demo:hash
curl -i http://localhost:8095/api/cache/demo-list:hash
curl -i http://localhost:8095/api/cache/demo:set
curl -i http://localhost:8095/api/cache/demo:zset  
```

