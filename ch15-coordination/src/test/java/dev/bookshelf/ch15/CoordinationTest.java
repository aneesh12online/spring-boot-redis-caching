package dev.bookshelf.ch15;

import static org.assertj.core.api.Assertions.assertThat;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpRequest.BodyPublishers;
import java.net.http.HttpResponse;
import java.net.http.HttpResponse.BodyHandlers;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

import dev.bookshelf.test.WithRedis;

@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@WithRedis
class CoordinationTest {

    @Autowired
    RedisLock lock;
    @Autowired
    RateLimiter limiter;
    @Autowired
    StringRedisTemplate redis;
    @LocalServerPort
    int port;

    final HttpClient http = HttpClient.newHttpClient();

    @Test
    void onlyOneHolderAtATime() {
        AtomicInteger inside = new AtomicInteger();
        AtomicInteger done = new AtomicInteger();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 50; i++) {
                pool.submit(() -> lock.tryWithLock("report", Duration.ofSeconds(5), token -> {
                    assertThat(inside.incrementAndGet()).isEqualTo(1);
                    sleep(5);
                    inside.decrementAndGet();
                    return done.incrementAndGet();
                }));
            }
        }
        assertThat(done.get()).isBetween(1, 49);
        assertThat(redis.hasKey("lock:report")).isFalse();
    }

    @Test
    void anExpiredLeaseIsNotReleasedByItsOldOwner() {
        lock.tryWithLock("import", Duration.ofMillis(50), firstToken -> {
            sleep(120); // a long pause: the lease runs out and someone else takes the lock
            redis.opsForValue().set("lock:import", "someone-else");
            return null;
        });
        assertThat(redis.opsForValue().get("lock:import")).isEqualTo("someone-else");
        redis.delete("lock:import");
        assertThat(lock.tryWithLock("import", Duration.ofSeconds(1), token -> token)).contains(2L);
    }

    /** Spring Data Redis 4.1 and Redis 8.4 can release a lock without a script. */
    @Test
    void compareAndDelete() {
        assumeTrue(redisAtLeast(8, 4), "DELEX needs Redis 8.4 or later");
        redis.opsForValue().set("lock:x", "me");
        assertThat(redis.compareAndDelete("lock:x", "not-me")).isFalse();
        assertThat(redis.compareAndDelete("lock:x", "me")).isTrue();

        redis.opsForValue().set("stock", "5");
        assertThat(redis.opsForValue().compareAndSet("stock", "5", "4")).isTrue();
        assertThat(redis.opsForValue().compareAndSet("stock", "5", "3")).isFalse();
    }

    @Test
    void tokenBucketAllowsBurstThenSteadyRate() {
        for (int i = 0; i < 5; i++) {
            assertThat(limiter.take("ada", 5, 10).allowed()).isTrue();
        }
        var denied = limiter.take("ada", 5, 10);
        assertThat(denied.allowed()).isFalse();
        assertThat(denied.retryAfter()).isBetween(Duration.ofMillis(1), Duration.ofMillis(100));
        sleep(150);
        assertThat(limiter.take("ada", 5, 10).allowed()).isTrue();
        assertThat(limiter.take("bob", 5, 10).remaining()).isEqualTo(4);
    }

    @Test
    void httpRateLimit() throws Exception {
        HttpResponse<String> last = null;
        for (int i = 0; i < 6; i++) {
            last = send(HttpRequest.newBuilder(uri("/search?q=redis")).build());
        }
        assertThat(last.statusCode()).isEqualTo(429);
        assertThat(last.headers().firstValue("Retry-After")).contains("1");
    }

    @Test
    void sessionIsStoredInRedis() throws Exception {
        var first = send(post("/wishlist?isbn=978-0001").build());
        String cookie = first.headers().firstValue("Set-Cookie").orElseThrow().split(";")[0];
        var second = send(post("/wishlist?isbn=978-0002").header("Cookie", cookie).build());
        assertThat(second.body()).isEqualTo("[\"978-0001\",\"978-0002\"]");
        assertThat(redis.keys("bookshelf:session:*")).hasSize(1);
        System.out.println(cookie.split("=")[0] + " / " + redis.keys("*") + " ttl="
                + redis.getExpire(redis.keys("bookshelf:session:*").iterator().next()));
    }

    @Test
    void retriesDoNotCreateASecondOrder() throws Exception {
        var first = send(post("/orders").header("Idempotency-Key", "abc").build());
        var retry = send(post("/orders").header("Idempotency-Key", "abc").build());
        assertThat(List.of(first.statusCode(), retry.statusCode())).containsExactly(201, 200);
        assertThat(retry.body()).isEqualTo(first.body());
    }

    private URI uri(String path) {
        return URI.create("http://localhost:" + port + path);
    }

    private HttpRequest.Builder post(String path) {
        return HttpRequest.newBuilder(uri(path)).POST(BodyPublishers.noBody());
    }

    private HttpResponse<String> send(HttpRequest request) throws Exception {
        return http.send(request, BodyHandlers.ofString());
    }

    private boolean redisAtLeast(int major, int minor) {
        var info = redis.execute((RedisCallback<java.util.Properties>) c -> c.serverCommands().info("server"));
        String[] version = info.getProperty("redis_version").split("\\.");
        return Integer.parseInt(version[0]) * 100 + Integer.parseInt(version[1]) >= major * 100 + minor;
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
