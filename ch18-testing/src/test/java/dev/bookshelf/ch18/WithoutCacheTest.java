package dev.bookshelf.ch18;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import dev.bookshelf.core.BookRepository;

/** Business tests do not need a cache. spring.cache.type=none keeps the annotations but stores nothing. */
@SpringBootTest(properties = "spring.cache.type=none")
class WithoutCacheTest {

    @Autowired
    CatalogService catalog;
    @Autowired
    BookRepository books;

    @Test
    void everyCallReachesTheRepository() {
        books.resetQueryCount();
        catalog.byIsbn("978-0001");
        catalog.byIsbn("978-0001");
        assertThat(books.queryCount()).isEqualTo(2);
    }
}
