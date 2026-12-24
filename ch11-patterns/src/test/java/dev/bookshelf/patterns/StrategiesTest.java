package dev.bookshelf.patterns;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;
import dev.bookshelf.patterns.strategy.CacheAsideBooks;
import dev.bookshelf.patterns.strategy.WriteBehindViews;
import dev.bookshelf.patterns.strategy.WriteThroughBooks;
import dev.bookshelf.test.WithRedis;

@SpringBootTest(properties = "bookshelf.views.flush-interval=1h")
@WithRedis
class StrategiesTest {

    @Autowired
    BookRepository books;
    @Autowired
    CacheAsideBooks aside;
    @Autowired
    WriteThroughBooks through;
    @Autowired
    WriteBehindViews views;
    @Autowired
    StringRedisTemplate redis;

    @BeforeEach
    void reset() {
        books.resetQueryCount();
    }

    @Test
    void cacheAside() {
        aside.find("978-0001");
        aside.find("978-0001");
        assertThat(books.queryCount()).isEqualTo(1);
        aside.changePrice("978-0001", 500);
        assertThat(aside.find("978-0001")).get().extracting(Book::priceCents).isEqualTo(500L);
    }

    @Test
    void writeThroughMakesTheNextReadAHit() {
        through.changePrice("978-0002", 600);
        assertThat(through.find("978-0002").priceCents()).isEqualTo(600);
        assertThat(books.queryCount()).isZero();
    }

    @Test
    void writeBehindFlushesInBatches() {
        for (int i = 0; i < 1000; i++) {
            views.viewed("978-0003");
        }
        assertThat(views.storedViews("978-0003")).isZero();
        views.flush();
        assertThat(views.storedViews("978-0003")).isEqualTo(1000);
        views.viewed("978-0003");
        views.flush();
        views.flush();
        assertThat(views.storedViews("978-0003")).isEqualTo(1001);
    }

    @Test
    void writeBehindRecoversAnInterruptedFlush() {
        redis.opsForHash().put("views:flushing", "978-0004", "7");
        views.viewed("978-0004");
        views.flush();
        assertThat(views.storedViews("978-0004")).isEqualTo(7);
        views.flush();
        assertThat(views.storedViews("978-0004")).isEqualTo(8);
    }
}
