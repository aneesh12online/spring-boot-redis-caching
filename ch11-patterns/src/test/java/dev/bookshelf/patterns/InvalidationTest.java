package dev.bookshelf.patterns;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.RedisTemplate;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;
import dev.bookshelf.patterns.invalidation.AuthorPages;
import dev.bookshelf.patterns.invalidation.PriceService;
import dev.bookshelf.patterns.invalidation.VersionedBookCache;
import dev.bookshelf.patterns.strategy.CacheAsideBooks;
import dev.bookshelf.test.WithRedis;

@SpringBootTest
@WithRedis
class InvalidationTest {

    @Autowired
    BookRepository books;
    @Autowired
    CacheAsideBooks aside;
    @Autowired
    RedisTemplate<String, Book> bookTemplate;
    @Autowired
    PriceService prices;
    @Autowired
    VersionedBookCache versioned;
    @Autowired
    AuthorPages pages;

    /** Replays the classic race step by step: a slow reader stores what it read before the update. */
    @Test
    void cacheAsideCanStoreAStaleValue() {
        Book readBeforeUpdate = books.findByIsbn("978-0001").orElseThrow();      // reader: miss, reads old row
        aside.changePrice("978-0001", 1234);                                     // writer: update and delete
        bookTemplate.opsForValue().set("aside:book:978-0001", readBeforeUpdate,  // reader: stores the old row
                Duration.ofMinutes(10));

        assertThat(aside.find("978-0001").orElseThrow().priceCents()).isNotEqualTo(1234); // stale for 10 minutes
    }

    @Test
    void versionCheckRejectsTheStaleValue() {
        Book readBeforeUpdate = books.findByIsbn("978-0002").orElseThrow();
        prices.changePrice("978-0002", 1234);                                    // after commit: caches version 2
        assertThat(versioned.putIfNewer(readBeforeUpdate)).isFalse();            // version 1 is refused

        books.resetQueryCount();
        assertThat(versioned.find("978-0002").orElseThrow().priceCents()).isEqualTo(1234);
        assertThat(books.queryCount()).isZero();
    }

    @Test
    void rollbackDoesNotTouchTheCache() {
        long before = versioned.find("978-0003").orElseThrow().priceCents();
        assertThatThrownBy(() -> prices.changePrice("978-0003", -1)).isInstanceOf(IllegalArgumentException.class);
        assertThat(versioned.find("978-0003").orElseThrow().priceCents()).isEqualTo(before);
    }

    @Test
    void generationsInvalidateManyKeysAtOnce() {
        AtomicInteger renders = new AtomicInteger();
        for (int round = 0; round < 2; round++) {
            for (int page = 1; page <= 3; page++) {
                pages.page("holt", page, () -> "html " + renders.incrementAndGet());
            }
        }
        assertThat(renders).hasValue(3);
        pages.invalidateAll("holt");
        assertThat(pages.page("holt", 1, () -> "html " + renders.incrementAndGet())).isEqualTo("html 4");
    }
}
