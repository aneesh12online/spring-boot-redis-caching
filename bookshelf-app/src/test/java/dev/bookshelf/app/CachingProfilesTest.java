package dev.bookshelf.app;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import dev.bookshelf.core.BookRepository;
import dev.bookshelf.test.WithRedis;

class CachingProfilesTest {

    @SpringBootTest(properties = "bookshelf.db.latency=0ms")
    abstract static class Base {

        @Autowired
        CatalogService catalog;
        @Autowired
        BookRepository books;

        @BeforeEach
        void reset() {
            books.resetQueryCount();
        }

        int queriesForTwoReads() {
            var first = catalog.byIsbn("978-0002");
            assertThat(catalog.byIsbn("978-0002")).isEqualTo(first);
            assertThat(catalog.cheapest(3)).isEqualTo(catalog.cheapest(3)).hasSize(3);
            return books.queryCount();
        }
    }

    @Nested
    class WithoutCache extends Base {
        @Test
        void everyReadHitsTheDatabase() {
            assertThat(queriesForTwoReads()).isEqualTo(4);
        }
    }

    @Nested
    @ActiveProfiles("caffeine")
    class WithCaffeine extends Base {
        @Test
        void secondReadIsCached() {
            assertThat(queriesForTwoReads()).isEqualTo(2);
        }
    }

    @Nested
    @ActiveProfiles("redis")
    @WithRedis
    class WithRedisCache extends Base {
        @Test
        void secondReadIsCached() {
            assertThat(queriesForTwoReads()).isEqualTo(2);
        }
    }
}
