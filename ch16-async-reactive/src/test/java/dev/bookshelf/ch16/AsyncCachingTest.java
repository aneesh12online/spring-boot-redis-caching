package dev.bookshelf.ch16;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.awaitility.Awaitility.await;

import java.util.concurrent.atomic.AtomicInteger;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.data.redis.core.StringRedisTemplate;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;
import dev.bookshelf.test.WithRedis;
import reactor.core.publisher.Mono;
import reactor.test.StepVerifier;

class AsyncCachingTest {

    @SpringBootTest
    @WithRedis
    abstract static class Base {
        @Autowired
        AsyncCatalog catalog;
        @Autowired
        BookRepository books;

        @BeforeEach
        void reset() {
            books.resetQueryCount();
        }
    }

    @Nested
    class OnRedis extends Base {

        @Autowired
        StringRedisTemplate redis;
        @Autowired
        ReactiveCacheAside aside;

        @Test
        void futuresMonosAndFluxesAreCachedByValue() {
            Book book = catalog.byIsbn("978-0001").join();
            await().untilAsserted(() -> assertThat(redis.hasKey("books::978-0001")).isTrue());
            StepVerifier.create(catalog.byIsbnReactive("978-0001")).expectNext(book).verifyComplete();
            assertThat(books.queryCount()).isEqualTo(1);

            StepVerifier.create(catalog.byAuthor("Mira Holt")).expectNextCount(2).verifyComplete();
            await().untilAsserted(() -> assertThat(redis.hasKey("bookLists::Mira Holt")).isTrue());
            StepVerifier.create(catalog.byAuthor("Mira Holt")).expectNextCount(2).verifyComplete();
            assertThat(books.queryCount()).isEqualTo(2);
        }

        @Test
        void reactiveCacheAside() {
            AtomicInteger loads = new AtomicInteger();
            Mono<Book> loader = Mono.fromSupplier(() -> {
                loads.incrementAndGet();
                return new Book("1", "T", "A", 1, 1, 1);
            });
            StepVerifier.create(aside.find("1", loader)).expectNextCount(1).verifyComplete();
            StepVerifier.create(aside.find("1", loader)).expectNextCount(1).verifyComplete();
            assertThat(loads).hasValue(1);
        }
    }

    @Nested
    @SpringBootTest(properties = { "spring.cache.type=caffeine", "spring.cache.caffeine.cache-mode=async" })
    class OnAsyncCaffeine extends Base {
        @Test
        void works() {
            catalog.byIsbn("978-0001").join();
            catalog.byIsbn("978-0001").join();
            assertThat(books.queryCount()).isEqualTo(1);
        }
    }

    @Nested
    @SpringBootTest(properties = "spring.cache.type=caffeine")
    class OnNativeCaffeine extends Base {
        @Test
        void isRejected() {
            assertThatThrownBy(() -> catalog.byIsbn("978-0001").join()).isInstanceOf(IllegalStateException.class)
                    .hasMessageContaining("AsyncCache");
        }
    }
}
