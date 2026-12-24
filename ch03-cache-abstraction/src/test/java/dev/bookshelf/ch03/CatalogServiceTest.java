package dev.bookshelf.ch03;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.util.concurrent.Executors;
import java.util.stream.IntStream;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.cache.CacheManager;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;

@SpringBootTest
class CatalogServiceTest {

    static final String ISBN = "978-0001";

    @Autowired
    CatalogService catalog;
    @Autowired
    BookRepository books;
    @Autowired
    CacheManager caches;

    @BeforeEach
    void reset() {
        caches.resetCaches();
        books.resetQueryCount();
    }

    @Test
    void secondCallIsServedFromTheCache() {
        catalog.findByIsbn(ISBN);
        catalog.findByIsbn(ISBN);
        assertThat(books.queryCount()).isEqualTo(1);
    }

    @Test
    void optionalIsUnwrappedAndEmptyIsCachedAsNull() {
        catalog.findByIsbn(ISBN);
        assertThat(caches.getCache("books").get(ISBN).get()).isInstanceOf(Book.class);

        catalog.findByIsbn("missing");
        catalog.findByIsbn("missing");
        assertThat(caches.getCache("books").get("missing").get()).isNull();
        assertThat(books.queryCount()).isEqualTo(2);
    }

    @Test
    void cachePutReplacesTheEntryAndEvictsTheList() {
        catalog.findByIsbn(ISBN);
        catalog.findByAuthor("Mira Holt");
        catalog.changePrice(ISBN, 4242);
        books.resetQueryCount();

        assertThat(catalog.findByIsbn(ISBN)).get().extracting(Book::priceCents).isEqualTo(4242L);
        assertThat(books.queryCount()).isZero();
        assertThat(catalog.findByAuthor("Mira Holt")).extracting(Book::priceCents).contains(4242L);
        assertThat(books.queryCount()).isEqualTo(1);
    }

    @Test
    void beforeInvocationEvictsEvenWhenTheMethodThrows() {
        catalog.findByIsbn(ISBN);
        assertThatThrownBy(catalog::reloadCatalog).hasMessage("import failed");
        assertThat(caches.getCache("books").get(ISBN)).isNull();
    }

    @Test
    void selfInvocationBypassesTheCache() {
        catalog.selfInvocation(ISBN);
        catalog.selfInvocation(ISBN);
        assertThat(books.queryCount()).isEqualTo(2);
    }

    @Test
    void syncLoadsOnceUnderConcurrency() {
        try (var pool = Executors.newFixedThreadPool(20)) {
            IntStream.range(0, 20).forEach(i -> pool.submit(() -> catalog.loadOnce(ISBN)));
        }
        assertThat(books.queryCount()).isEqualTo(1);
    }

    @Test
    void exceptionsAreNotCached() {
        assertThatThrownBy(() -> catalog.loadOnce("missing"));
        assertThatThrownBy(() -> catalog.loadOnce("missing"));
        assertThat(books.queryCount()).isEqualTo(2);
    }
}
