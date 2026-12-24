package dev.bookshelf.patterns.strategy;

import java.time.Duration;

import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Component;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;

/** Every write updates the database and then the cache, so the next read is a hit. */
@Component
public class WriteThroughBooks {

    private final RedisTemplate<String, Book> cache;
    private final BookRepository books;

    public WriteThroughBooks(RedisTemplate<String, Book> cache, BookRepository books) {
        this.cache = cache;
        this.books = books;
    }

    public Book changePrice(String isbn, long priceCents) {
        Book saved = books.updatePrice(isbn, priceCents);
        cache.opsForValue().set("through:book:" + isbn, saved, Duration.ofMinutes(10));
        return saved;
    }

    public Book find(String isbn) {
        return cache.opsForValue().get("through:book:" + isbn);
    }
}
