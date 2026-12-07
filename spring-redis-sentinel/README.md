# Spring Boot Redis with Redis Sentinel

A simple Spring Boot 3 REST service that stores and retrieves values through Redis Sentinel.

The Docker Compose stack contains:

- one Redis master
- two Redis replicas
- three Redis Sentinel processes
- a Spring Boot REST application

Redis Sentinel monitors the Redis master and promotes a replica automatically if the master becomes unavailable. Spring Data Redis uses Sentinel discovery, so the application does not write the current master address into application code.

## Ports

| Component | Container port | Host port |
|---|---:|---:|
| Spring REST service | 8095 | 8095 |
| Redis master | 6379 | 6379 |
| Redis replica 1 | 6379 | 6380 |
| Redis replica 2 | 6379 | 6381 |
| Sentinel 1 | 26379 | 26379 |
| Sentinel 2 | 26379 | 26380 |
| Sentinel 3 | 26379 | 26381 |

## Run with Docker Compose

```bash
cd spring-redis-sentinel
docker compose up --build -d
docker compose ps
```

Open the health endpoint:

```bash
curl http://localhost:8095/actuator/health
```

Stop the stack:

```bash
docker compose down -v
```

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

## Run locally without the Spring app in Docker

Start Redis and Sentinels only:

```bash
docker compose up -d redis-master redis-replica-1 redis-replica-2 redis-sentinel-1 redis-sentinel-2 redis-sentinel-3
./gradlew bootRun
```

The local `application.yml` already points to the three host-published Sentinel ports.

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
