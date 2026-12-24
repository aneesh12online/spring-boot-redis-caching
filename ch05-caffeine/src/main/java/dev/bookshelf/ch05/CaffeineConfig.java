package dev.bookshelf.ch05;

import java.time.Duration;

import org.springframework.boot.cache.autoconfigure.CacheManagerCustomizer;
import org.springframework.cache.caffeine.CaffeineCacheManager;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import com.github.benmanes.caffeine.cache.Caffeine;
import com.github.benmanes.caffeine.cache.Expiry;
import com.github.benmanes.caffeine.cache.LoadingCache;
import com.github.benmanes.caffeine.cache.Ticker;

import dev.bookshelf.core.Book;
import dev.bookshelf.core.BookRepository;

@Configuration
class CaffeineConfig {

    /** Replaced by a manual clock in tests. */
    @Bean
    Ticker ticker() {
        return Ticker.systemTicker();
    }

    /** Caches that need something other than the shared spec. */
    @Bean
    CacheManagerCustomizer<CaffeineCacheManager> perCacheSettings(Ticker ticker) {
        return manager -> {
            manager.registerCustomCache("descriptions", Caffeine.newBuilder()
                    .maximumWeight(1_000_000)
                    .weigher((Object isbn, Object text) -> ((String) text).length())
                    .recordStats()
                    .build());
            manager.registerCustomCache("availability", Caffeine.newBuilder()
                    .maximumSize(10_000)
                    .expireAfter(Expiry.writing((Object isbn, Object stock) -> ttlFor((Integer) stock)))
                    .ticker(ticker)
                    .build());
        };
    }

    /** Low stock changes quickly, so remember it for less time. */
    static Duration ttlFor(int stock) {
        return stock < 5 ? Duration.ofSeconds(5) : Duration.ofMinutes(5);
    }

    /** Serves the old value while one background thread reloads it. */
    @Bean
    LoadingCache<String, Book> refreshingBooks(BookRepository books, Ticker ticker) {
        return Caffeine.newBuilder()
                .maximumSize(1_000)
                .refreshAfterWrite(Duration.ofMinutes(1))
                .expireAfterWrite(Duration.ofMinutes(10))
                .ticker(ticker)
                .build(isbn -> books.findByIsbn(isbn).orElse(null));
    }
}
