package dev.bookshelf.ch05;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.cache.CacheManager;
import org.springframework.cache.caffeine.CaffeineCache;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;

import com.github.benmanes.caffeine.cache.LoadingCache;
import com.github.benmanes.caffeine.cache.Ticker;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;

@SpringBootTest
class CaffeineTest {

    static class ManualTicker implements Ticker {
        final AtomicLong nanos = new AtomicLong();

        @Override
        public long read() {
            return nanos.get();
        }

        void advance(Duration duration) {
            nanos.addAndGet(duration.toNanos());
        }
    }

    @TestConfiguration
    static class ManualTime {
        @Bean
        @Primary
        ManualTicker manualTicker() {
            return new ManualTicker();
        }
    }

    @Autowired
    ManualTicker ticker;
    @Autowired
    StockService stock;
    @Autowired
    BookRepository books;
    @Autowired
    CacheManager caches;
    @Autowired
    LoadingCache<String, Book> refreshingBooks;

    @BeforeEach
    void reset() {
        caches.resetCaches();
        books.resetQueryCount();
    }

    @Test
    void lowStockExpiresSooner() {
        stock.stockOf("978-0002"); // 4 left: cached for 5 seconds
        stock.stockOf("978-0003"); // 30 left: cached for 5 minutes
        ticker.advance(Duration.ofSeconds(6));
        stock.stockOf("978-0002");
        stock.stockOf("978-0003");
        assertThat(books.queryCount()).isEqualTo(3);
    }

    @Test
    void refreshServesTheOldValueFirst() {
        long oldPrice = refreshingBooks.get("978-0005").priceCents();
        books.updatePrice("978-0005", 777);
        ticker.advance(Duration.ofMinutes(2));

        assertThat(refreshingBooks.get("978-0005").priceCents()).isEqualTo(oldPrice);
        await().untilAsserted(() -> assertThat(refreshingBooks.get("978-0005").priceCents()).isEqualTo(777));
    }

    @Test
    void statsCountHitsAndMisses() {
        stock.byIsbn("978-0001");
        stock.byIsbn("978-0001");
        stock.byIsbn("978-0001");
        var stats = ((CaffeineCache) caches.getCache("books")).getNativeCache().stats();
        assertThat(stats.hitCount()).isEqualTo(2);
        assertThat(stats.missCount()).isEqualTo(1);
    }
}
