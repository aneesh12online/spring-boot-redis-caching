package dev.bookshelf.ch07;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.within;
import static org.awaitility.Awaitility.await;
import static org.junit.jupiter.api.Assumptions.assumeTrue;

import java.time.Duration;
import java.time.LocalDate;
import java.util.Arrays;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.stream.IntStream;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.StringRedisTemplate;

import dev.bookshelf.test.WithRedis;

@SpringBootTest
@WithRedis
class RedisTemplateTest {

    static final LocalDate TODAY = LocalDate.of(2026, 12, 24);

    @Autowired
    StringRedisTemplate redis;
    @Autowired
    StringBasics basics;
    @Autowired
    Bulk bulk;
    @Autowired
    Bestsellers bestsellers;
    @Autowired
    Cart cart;
    @Autowired
    Visits visits;

    @Test
    void valuesAndExpiry() {
        assertThat(basics.editBanner("ignored")).isFalse();
        basics.announce("Free shipping");
        assertThat(redis.getExpire("shop:banner")).isBetween(1795L, 1800L);
        redis.expire("shop:banner", Duration.ofSeconds(60));
        assertThat(basics.editBanner("Free shipping today")).isTrue();
        assertThat(basics.banner()).isEqualTo("Free shipping today");
        assertThat(redis.getExpire("shop:banner")).isBetween(55L, 60L);
    }

    @Test
    void multiGetKeepsOrderAndReturnsNullForMissing() {
        redis.opsForValue().multiSet(Map.of("title:1", "One", "title:3", "Three"));
        assertThat(basics.titles(List.of("1", "2", "3"))).isEqualTo(Arrays.asList("One", null, "Three"));
    }

    @Test
    void pipeliningSavesRoundTrips() {
        Map<String, String> entries = new TreeMap<>();
        IntStream.range(0, 5_000).forEach(i -> entries.put("bulk:" + i, "value " + i));
        long t0 = System.nanoTime();
        bulk.saveOneByOne(entries);
        long t1 = System.nanoTime();
        assertThat(bulk.savePipelined(entries)).hasSize(5_000);
        long t2 = System.nanoTime();
        System.out.printf("5000 SETs one by one: %d ms, pipelined: %d ms%n", (t1 - t0) / 1_000_000, (t2 - t1) / 1_000_000);
        assertThat(bulk.keysLike("bulk:*")).hasSize(5_000);
    }

    @Test
    void transactionReturnsAllResults() {
        redis.opsForValue().set("stock:berlin", "10");
        assertThat(bulk.moveStock("stock:berlin", "stock:hamburg", 3)).containsExactly(7L, 3L);
    }

    @Test
    void scriptRefusesToGoBelowZero() {
        redis.opsForValue().set("stock:berlin", "2");
        assertThat(bulk.moveStockIfAvailable("stock:berlin", "stock:hamburg", 3)).isEqualTo(-1);
        assertThat(bulk.moveStockIfAvailable("stock:berlin", "stock:hamburg", 2)).isEqualTo(2);
        assertThat(redis.opsForValue().get("stock:berlin")).isEqualTo("0");
    }

    @Test
    void bestsellerLists() {
        bestsellers.sold("978-0001", 3, TODAY);
        bestsellers.sold("978-0002", 5, TODAY);
        bestsellers.sold("978-0001", 4, TODAY.minusDays(1));
        assertThat(bestsellers.top(1, TODAY)).containsExactly(new Bestsellers.Entry("978-0002", 5));
        assertThat(bestsellers.rank("978-0001", TODAY)).isEqualTo(2);
        assertThat(bestsellers.rank("978-0005", TODAY)).isNull();
        assertThat(bestsellers.topOfWeek(1, TODAY)).containsExactly(new Bestsellers.Entry("978-0001", 7));
    }

    @Test
    void cartLinesCanExpireOneByOne() {
        assertThat(cart.add("ada", "978-0001", 1)).isEqualTo(1);
        assertThat(cart.add("ada", "978-0001", 2)).isEqualTo(3);
        cart.add("ada", "978-0002", 1);

        assumeTrue(supportsFieldExpiry(), "needs Redis 7.4 or later");
        cart.reserve("ada", "978-0002", Duration.ofMillis(100));
        await().untilAsserted(() -> assertThat(cart.lines("ada")).containsOnlyKeys("978-0001"));
    }

    @Test
    void visitTracking() {
        for (int i = 1; i <= 12; i++) {
            visits.viewed("ada", "book-" + i, TODAY);
        }
        assertThat(visits.viewed("ada", "book-5", TODAY)).isEqualTo(2);
        assertThat(visits.recentlyViewed("ada")).hasSize(10).startsWith("book-5", "book-12").doesNotHaveDuplicates();

        IntStream.range(0, 10_000).forEach(i -> redis.opsForHyperLogLog().add("visitors:" + TODAY, "c" + i));
        long unique = visits.uniqueVisitors(TODAY);
        System.out.println("10,001 real visitors, estimated " + unique);
        assertThat(unique).isCloseTo(10_001, within(300L));

        visits.tag("978-0001", "java", "caching");
        visits.tag("978-0002", "java");
        assertThat(visits.withAllTags("java", "caching")).containsExactly("978-0001");
    }

    private boolean supportsFieldExpiry() {
        String version = redis.execute((RedisCallback<String>) c -> c.serverCommands().info("server").getProperty("redis_version"));
        String[] parts = version.split("\\.");
        return Integer.parseInt(parts[0]) * 100 + Integer.parseInt(parts[1]) >= 704;
    }
}
