package dev.bookshelf.ch18;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;

import java.util.Optional;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.cache.CacheManager;
import org.springframework.cache.annotation.EnableCaching;
import org.springframework.cache.concurrent.ConcurrentMapCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.context.junit.jupiter.SpringJUnitConfig;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;

/** Checks the annotations only: no database, no Redis, no Spring Boot. */
@SpringJUnitConfig
class CachingBehaviourTest {

    @Configuration
    @EnableCaching
    @Import(CatalogService.class)
    static class Config {
        @Bean
        CacheManager cacheManager() {
            return new ConcurrentMapCacheManager("books");
        }
    }

    @MockitoBean
    BookRepository books;
    @Autowired
    CatalogService catalog;
    @Autowired
    CacheManager caches;

    final Book book = new Book("1", "T", "A", 100, 1, 1);

    @BeforeEach
    void reset() {
        caches.resetCaches();
        given(books.findByIsbn("1")).willReturn(Optional.of(book));
    }

    @Test
    void secondReadDoesNotReachTheRepository() {
        assertThat(catalog.byIsbn("1")).isEqualTo(book);
        assertThat(catalog.byIsbn("1")).isEqualTo(book);
        verify(books, times(1)).findByIsbn("1");
    }

    @Test
    void priceChangeEvicts() {
        catalog.byIsbn("1");
        catalog.changePrice("1", 200);
        assertThat(caches.getCache("books").get("1")).isNull();
    }
}
