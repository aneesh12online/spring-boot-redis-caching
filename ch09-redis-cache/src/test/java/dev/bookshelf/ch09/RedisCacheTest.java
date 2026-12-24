package dev.bookshelf.ch09;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;
import org.springframework.data.redis.cache.RedisCache;
import org.springframework.data.redis.core.StringRedisTemplate;

import dev.bookshelf.core.BookRepository;
import dev.bookshelf.test.WithRedis;

@SpringBootTest
@WithRedis
class RedisCacheTest {

    @Autowired
    CatalogService catalog;
    @Autowired
    BookRepository books;
    @Autowired
    CacheManager caches;
    @Autowired
    StringRedisTemplate redis;

    @BeforeEach
    void reset() {
        books.resetQueryCount();
    }

    @Test
    void keyValueAndTtlInRedis() {
        catalog.byIsbn("978-0001");
        assertThat(catalog.byIsbn("978-0001").title()).isEqualTo("The Patient Cache");
        assertThat(books.queryCount()).isEqualTo(1);

        String key = "bookshelf:v1:books::978-0001";
        assertThat(redis.keys("*")).containsExactly(key);
        assertThat(redis.opsForValue().get(key)).startsWith("{\"isbn\":\"978-0001\"");
        assertThat(redis.getExpire(key)).isBetween(480L, 720L);
    }

    @Test
    void listsHaveTheirOwnTtlAndType() {
        catalog.byAuthor("Mira Holt");
        assertThat(catalog.byAuthor("Mira Holt")).hasSize(2).first().satisfies(b -> assertThat(b.stock()).isEqualTo(4));
        assertThat(books.queryCount()).isEqualTo(1);
        assertThat(redis.getExpire("bookshelf:v1:booksByAuthor::Mira Holt")).isBetween(55L, 60L);
    }

    @Test
    void evictIsVisibleImmediately() {
        catalog.byIsbn("978-0003");
        catalog.changePrice("978-0003", 111);
        assertThat(catalog.byIsbn("978-0003").priceCents()).isEqualTo(111);
    }

    @Test
    void nullsAreNotStored() {
        assertThat(catalog.byIsbn("missing")).isNull();
        assertThat(redis.keys("*")).isEmpty();
    }

    @Test
    void misspelledCacheNamesFail() {
        assertThatThrownBy(() -> catalog.withTypo("978-0001"))
                .isInstanceOf(IllegalArgumentException.class).hasMessageContaining("Cannot find cache named 'boks'");
    }

    @Test
    void clearRemovesOnlyThisCache() {
        catalog.byIsbn("978-0001");
        catalog.byAuthor("Mira Holt");
        redis.opsForValue().set("unrelated", "1");
        caches.getCache("books").clear();
        assertThat(redis.keys("*")).containsExactlyInAnyOrder("unrelated", "bookshelf:v1:booksByAuthor::Mira Holt");
    }

    @Test
    void statistics() {
        catalog.byIsbn("978-0002");
        catalog.byIsbn("978-0002");
        var stats = ((RedisCache) caches.getCache("books")).getStatistics();
        assertThat(stats.getHits()).isPositive();
        assertThat(stats.getMisses()).isPositive();
    }

    @Test
    void jitterStaysInRange() {
        var ttl = CacheConfig.jitter(Duration.ofMinutes(10), 0.2);
        for (int i = 0; i < 1000; i++) {
            assertThat(ttl.getTimeToLive("k", null)).isBetween(Duration.ofMinutes(8), Duration.ofMinutes(12));
        }
    }
}
