package dev.bookshelf.patterns;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.Duration;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.function.Supplier;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import dev.bookshelf.patterns.stampede.ProtectedCache;
import dev.bookshelf.test.WithRedis;

@SpringBootTest
@WithRedis
class StampedeTest {

    static final Duration TTL = Duration.ofSeconds(30);

    @Autowired
    ProtectedCache cache;

    final AtomicInteger loads = new AtomicInteger();

    String slowLoad() {
        loads.incrementAndGet();
        sleep(200);
        return "bestsellers";
    }

    /** 50 callers ask for the same missing key at the same moment. */
    int loadsFor(Supplier<String> call) throws Exception {
        loads.set(0);
        CountDownLatch start = new CountDownLatch(1);
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int i = 0; i < 50; i++) {
                pool.submit(() -> {
                    start.await();
                    return call.get();
                });
            }
            start.countDown();
        }
        return loads.get();
    }

    @Test
    void unprotectedCacheLetsEveryoneThrough() throws Exception {
        int count = loadsFor(() -> cache.unprotected("top", TTL, this::slowLoad));
        System.out.println("unprotected: " + count + " loads for 50 callers");
        assertThat(count).isGreaterThan(10);
    }

    @Test
    void singleFlightLoadsOnce() throws Exception {
        assertThat(loadsFor(() -> cache.singleFlight("top", TTL, this::slowLoad))).isEqualTo(1);
    }

    /** 20 clients read one hot key for three seconds. The value is fresh for one second, a load takes 200 ms. */
    @Test
    void steadyTrafficOnAHotKey() throws Exception {
        Duration fresh = Duration.ofSeconds(1);
        int[] plain = steadyTraffic("unprotected", () -> cache.unprotected("hot:1", fresh, this::slowLoad));
        int[] early = steadyTraffic("early refresh", () -> cache.earlyRefresh("hot:2", fresh, this::slowLoad));
        int[] single = steadyTraffic("single flight", () -> cache.singleFlight("hot:3", fresh, this::slowLoad));
        int[] soft = steadyTraffic("soft expiry",
                () -> cache.softExpiry("hot:4", fresh, Duration.ofMinutes(1), this::slowLoad));

        assertThat(single[0]).isLessThanOrEqualTo(4);
        assertThat(soft[0]).isLessThanOrEqualTo(4);
        assertThat(soft[1]).isLessThanOrEqualTo(soft[0]);     // only the caller that reloads is slow
        assertThat(plain[1]).isGreaterThan(soft[1]);
        assertThat(early[0]).isPositive();
    }

    /** Returns { loads, slow calls }, not counting the first fill. */
    private int[] steadyTraffic(String label, Supplier<String> call) throws Exception {
        call.get();
        loads.set(0);
        AtomicInteger slow = new AtomicInteger();
        AtomicInteger calls = new AtomicInteger();
        try (var pool = Executors.newVirtualThreadPerTaskExecutor()) {
            for (int client = 0; client < 20; client++) {
                pool.submit(() -> {
                    long end = System.nanoTime() + Duration.ofSeconds(3).toNanos();
                    while (System.nanoTime() < end) {
                        long before = System.nanoTime();
                        call.get();
                        calls.incrementAndGet();
                        if (System.nanoTime() - before > 100_000_000L) {
                            slow.incrementAndGet();
                        }
                        sleep(10);
                    }
                });
            }
        }
        System.out.printf("%s: %d calls, %d loads, %d slow calls%n", label, calls.get(), loads.get(), slow.get());
        return new int[] { loads.get(), slow.get() };
    }

    @Test
    void negativeCachingStopsRepeatedLookups() {
        Supplier<String> nothing = () -> {
            loads.incrementAndGet();
            return null;
        };
        loads.set(0);
        for (int i = 0; i < 100; i++) {
            assertThat(cache.withNegativeCaching("isbn:nope", TTL, Duration.ofMillis(300), nothing)).isNull();
        }
        assertThat(loads).hasValue(1);
        sleep(350);
        cache.withNegativeCaching("isbn:nope", TTL, Duration.ofMillis(300), nothing);
        assertThat(loads).hasValue(2);
    }

    private static void sleep(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
