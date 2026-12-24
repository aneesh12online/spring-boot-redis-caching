package dev.bookshelf.ch03;

import java.util.List;
import java.util.Optional;

import org.springframework.cache.annotation.CacheConfig;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.CachePut;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.cache.annotation.Caching;
import org.springframework.stereotype.Service;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;

@Service
@CacheConfig(cacheNames = "books")
public class CatalogService {

    private final BookRepository books;

    public CatalogService(BookRepository books) {
        this.books = books;
    }

    @Cacheable
    public Optional<Book> findByIsbn(String isbn) {
        return books.findByIsbn(isbn);
    }

    @Cacheable(cacheNames = "booksByAuthor")
    public List<Book> findByAuthor(String author) {
        return books.findByAuthor(author);
    }

    @Caching(
            put = @CachePut(key = "#isbn"),
            evict = @CacheEvict(cacheNames = "booksByAuthor", key = "#result.author()"))
    public Book changePrice(String isbn, long priceCents) {
        return books.updatePrice(isbn, priceCents);
    }

    @CacheEvict
    public void forget(String isbn) {
    }

    @CacheEvict(allEntries = true, beforeInvocation = true)
    public void reloadCatalog() {
        throw new IllegalStateException("import failed");
    }

    @Cacheable(sync = true)
    public Book loadOnce(String isbn) {
        return books.findByIsbn(isbn).orElseThrow();
    }

    /** Broken on purpose: the call to findByIsbn does not go through the proxy. */
    public Optional<Book> selfInvocation(String isbn) {
        return findByIsbn(isbn);
    }
}
