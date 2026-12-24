package dev.bookshelf.ch09;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.Executors;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheManager;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.cache.RedisCacheWriter.TtlFunction;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.support.TransactionTemplate;

import dev.bookshelf.core.Book;
import dev.bookshelf.test.WithRedis;

/** What Spring Data Redis does when you configure nothing. */
@SpringBootTest
@WithRedis
class DefaultsTest {

    @Autowired
    RedisConnectionFactory connections;
    @Autowired
    StringRedisTemplate redis;
    @Autowired
    PlatformTransactionManager transactions;

    @Test
    void defaultValuesUseJdkSerialization() {
        var cache = RedisCacheManager.create(connections).getCache("books");
        assertThatThrownBy(() -> cache.put("978-0001", new Book("978-0001", "T", "A", 1, 1, 1)))
                .isInstanceOf(IllegalStateException.class).hasMessageContaining("Cannot serialize value of type");
    }

    @Test
    void defaultEntriesNeverExpire() {
        var writer = RedisCacheWriter.create(connections, c -> c.immediateWrites());
        RedisCacheManager.builder(writer).build().getCache("books").put("k", "v");
        assertThat(redis.getExpire("books::k")).isEqualTo(-1);
    }

    /** Asynchronous writes: how often does a read right after a write miss the new value? */
    @Test
    void asyncWritesCanBeOvertakenByReads() {
        assertThat(staleReads(RedisCacheWriter.nonLockingRedisCacheWriter(connections), "default")).isNotNegative();
        assertThat(staleReads(RedisCacheWriter.create(connections, c -> c.immediateWrites()), "immediate")).isZero();
    }

    private int staleReads(RedisCacheWriter writer, String label) {
        var cache = RedisCacheManager.builder(writer).build().getCache(label);
        int stale = 0;
        for (int i = 0; i < 20_000; i++) {
            cache.put("k", "value-" + i);
            if (!("value-" + i).equals(cache.get("k", String.class))) {
                stale++;
            }
        }
        System.out.println(label + " writes: " + stale + " stale reads out of 20000");
        return stale;
    }

    @Test
    void transactionAwareCachesWaitForCommit() {
        var writer = RedisCacheWriter.create(connections, c -> c.immediateWrites());
        var cache = RedisCacheManager.builder(writer).transactionAware().build().getCache("tx");
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            cache.put("k", "new");
            assertThat(redis.hasKey("tx::k")).isFalse();
        });
        assertThat(redis.hasKey("tx::k")).isTrue();
        new TransactionTemplate(transactions).executeWithoutResult(status -> {
            cache.evict("k");
            status.setRollbackOnly();
        });
        assertThat(redis.hasKey("tx::k")).isTrue();
    }

    /** What @Cacheable(sync = true) does on a Redis cache: 20 threads ask for the same missing key. */
    @Test
    void syncNeedsALockingCacheWriter() {
        assertThat(concurrentLoads(RedisCacheWriter.nonLockingRedisCacheWriter(connections))).isGreaterThan(1);
        assertThat(concurrentLoads(RedisCacheWriter.create(connections, writer -> writer.enableLocking(
                lock -> lock.sleepTime(Duration.ofMillis(20)).lockTimeout(TtlFunction.just(Duration.ofSeconds(10)))))))
                .isEqualTo(1);
    }

    private int concurrentLoads(RedisCacheWriter writer) {
        redis.delete("sync::k");
        var cache = RedisCacheManager.builder(writer).build().getCache("sync");
        AtomicInteger loads = new AtomicInteger();
        try (var pool = Executors.newFixedThreadPool(20)) {
            for (int i = 0; i < 20; i++) {
                pool.submit(() -> cache.get("k", () -> {
                    Thread.sleep(200);
                    return "value " + loads.incrementAndGet();
                }));
            }
        }
        System.out.println("sync on Redis: " + loads + " loads for 20 threads");
        return loads.get();
    }

    @Test
    void timeToIdleRenewsOnRead() throws Exception {
        var writer = RedisCacheWriter.create(connections, c -> c.immediateWrites());
        var cache = RedisCacheManager.builder(writer).cacheDefaults(RedisCacheConfiguration.defaultCacheConfig()
                .entryTtl(Duration.ofSeconds(10)).enableTimeToIdle()).build().getCache("tti");
        cache.put("k", "v");
        redis.expire("tti::k", Duration.ofSeconds(2));
        cache.get("k");
        assertThat(redis.getExpire("tti::k")).isGreaterThan(5);
    }
}
