# Caching with Spring Boot 4 and Redis: companion code

Runnable samples for the book *Caching with Spring Boot 4 and Redis* by Aneesh Kumar. Every listing with a file name in the book is copied from this repository.

Spring Boot 4.2.1, Java 21, Spring Data Redis 4.2, Lettuce 7.8, Caffeine 3.3, Jackson 3.1, Spring Data Valkey 2.0.

## Prerequisites

- JDK 21 or later (the Maven wrapper downloads Maven)
- For the tests, one of: `redis-server` on the `PATH`, or Docker (used through Testcontainers)
- Chapter 19 also needs `openssl`, Chapter 21 needs `redis-cli`, Chapter 22 needs `valkey-server`

Redis 7.0 or later works. Tests for newer commands are skipped on older servers.

## Run

```bash
./mvnw verify                          # build and test everything
./mvnw test -pl ch09-redis-cache -am   # one chapter

./mvnw package -pl bookshelf-app -am -DskipTests
java -jar bookshelf-app/target/bookshelf-app-1.0.0.jar --spring.profiles.active=redis
curl localhost:8080/books/978-0001
java bookshelf-app/load/Load.java http://localhost:8080 20000 20
```

The demo application has no cache by default. The profiles `caffeine` and `redis` switch one on. `redis` expects a server at `REDIS_HOST` and `REDIS_PORT` (default `localhost:6379`).

A server for trying things out: `cd infra && docker compose up -d redis`.

## Modules

| Module | Chapters | Content |
|---|---|---|
| `bookshelf-core` | all | Domain and a slow H2 repository that counts queries |
| `bookshelf-test-support` | all | `@WithRedis`: starts a real Redis for tests |
| `bookshelf-app` | 2 | Demo application and load generator |
| `ch03-cache-abstraction` | 3, 4 | Annotations, keys, conditions |
| `ch05-caffeine` | 5 | Local caches, statistics, expiry with a fake clock |
| `ch07-redis-template` | 6, 7, 10 | Templates, pipelines, scripts, data structures |
| `ch08-serialization` | 8 | Jackson 3 formats, sizes, versioned values |
| `ch09-redis-cache` | 9 | `RedisCacheManager` in detail |
| `ch11-patterns` | 11, 12, 13 | Cache-aside, write-behind, invalidation, stampedes |
| `ch14-multilevel` | 14 | Caffeine in front of Redis with Pub/Sub |
| `ch15-coordination` | 15 | Locks, rate limits, sessions, idempotency keys |
| `ch16-async-reactive` | 16 | `CompletableFuture`, `Mono`, `Flux` |
| `ch17-observability` | 17 | Metrics and health |
| `ch18-testing` | 18 | Slices, round trips, Testcontainers |
| `ch19-security` | 19 | ACL and mutual TLS |
| `ch20-resilience` | 20 | Timeouts, error handler, circuit breaker |
| `ch21-high-availability` | 21 | Sentinel and Cluster failover |
| `ch22-valkey` | 22 | Spring Data Valkey |
| `infra` | 6, 17, 23 | Compose, Redis configuration, alerts, Kubernetes |

## What was tested

All modules were built and tested with JDK 21 against Redis 8.12.2. The Redis modules also ran against Redis 7.0.15 and Valkey 9.2.2. The Compose file, the Kubernetes manifests, the alert rules, the Testcontainers test and the Maven wrapper were not run.

The passwords in `ch19-security/src/main/resources/users.acl` are placeholders for the test. Change them before you use the file.

## License

MIT, see [LICENSE](LICENSE).
