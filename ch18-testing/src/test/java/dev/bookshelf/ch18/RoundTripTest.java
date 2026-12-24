package dev.bookshelf.ch18;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;

import dev.bookshelf.core.Book;
import dev.bookshelf.test.WithRedis;

/** Stores and reads every cached type once. Catches serialization mistakes that a map-based cache hides. */
@SpringBootTest(properties = "spring.cache.type=redis")
@WithRedis
class RoundTripTest {

    @Autowired
    CacheManager caches;

    @Test
    void bookSurvivesTheRoundTrip() {
        Book book = new Book("978-0001", "Ünïcode & \"quotes\"", "A", 2999, 12, 3);
        caches.getCache("books").put("978-0001", book);
        org.awaitility.Awaitility.await().untilAsserted(
                () -> assertThat(caches.getCache("books").get("978-0001", Book.class)).isEqualTo(book));
    }
}
