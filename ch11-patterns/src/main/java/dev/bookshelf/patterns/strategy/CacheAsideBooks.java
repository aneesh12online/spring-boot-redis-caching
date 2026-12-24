package dev.bookshelf.patterns.strategy;

import java.time.Duration;
import java.util.Optional;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;

/** The application talks to both stores. This is what @Cacheable and @CacheEvict do for you. */
@Component
public class CacheAsideBooks {

    private static final Duration TTL = Duration.ofMinutes(10);

    private final RedisTemplate<String, Book> cache;
    private final BookRepository books;

    public CacheAsideBooks(RedisTemplate<String, Book> cache, BookRepository books) {
        this.cache = cache;
        this.books = books;
    }

    public Optional<Book> find(String isbn) {
        Book cached = cache.opsForValue().get(key(isbn));
        if (cached != null) {
            return Optional.of(cached);
        }
        Optional<Book> loaded = books.findByIsbn(isbn);
        loaded.ifPresent(book -> cache.opsForValue().set(key(isbn), book, TTL));
        return loaded;
    }

    public void changePrice(String isbn, long priceCents) {
        books.updatePrice(isbn, priceCents);
        cache.delete(key(isbn));
    }

    static String key(String isbn) {
        return "aside:book:" + isbn;
    }
}
