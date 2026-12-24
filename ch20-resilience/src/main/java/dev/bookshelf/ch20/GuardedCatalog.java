package dev.bookshelf.ch20;

import java.time.Duration;
import java.util.function.Supplier;

import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Service;

import dev.bookshelf.core.BookRepository;
import io.github.resilience4j.circuitbreaker.CircuitBreaker;

@Service
public class GuardedCatalog {

    private final BookRepository books;
    private final StringRedisTemplate redis;
    private final CircuitBreaker breaker;

    public GuardedCatalog(BookRepository books, StringRedisTemplate redis, CircuitBreaker breaker) {
        this.books = books;
        this.redis = redis;
        this.breaker = breaker;
    }

    /** Protected by the CacheErrorHandler. */
    @Cacheable("titles")
    public String title(String isbn) {
        return books.findByIsbn(isbn).orElseThrow().title();
    }

    @CacheEvict("titles")
    public void forget(String isbn) {
    }

    /** Hand-written cache-aside, protected by a circuit breaker: after a few failures Redis is not even asked. */
    public String titleWithBreaker(String isbn) {
        String key = "guarded:" + isbn;
        String cached = quietly(() -> redis.opsForValue().get(key));
        if (cached != null) {
            return cached;
        }
        String title = books.findByIsbn(isbn).orElseThrow().title();
        quietly(() -> {
            redis.opsForValue().set(key, title, Duration.ofMinutes(10));
            return null;
        });
        return title;
    }

    private String quietly(Supplier<String> redisCall) {
        try {
            return breaker.executeSupplier(redisCall);
        } catch (RuntimeException e) {
            return null; // includes CallNotPermittedException while the breaker is open
        }
    }
}
