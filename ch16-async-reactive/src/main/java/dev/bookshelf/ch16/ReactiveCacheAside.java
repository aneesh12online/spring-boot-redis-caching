package dev.bookshelf.ch16;

import java.time.Duration;

import org.springframework.data.redis.core.ReactiveRedisTemplate;
import org.springframework.stereotype.Component;

import dev.bookshelf.core.Book;
import reactor.core.publisher.Mono;

@Component
public class ReactiveCacheAside {

    private final ReactiveRedisTemplate<String, Book> redis;

    public ReactiveCacheAside(ReactiveRedisTemplate<String, Book> redis) {
        this.redis = redis;
    }

    public Mono<Book> find(String isbn, Mono<Book> loader) {
        String key = "reactive:" + isbn;
        return redis.opsForValue().get(key)
                .timeout(Duration.ofMillis(200))
                .onErrorResume(e -> Mono.empty())           // a broken cache is a miss
                .switchIfEmpty(Mono.defer(() -> loader.flatMap(book -> redis.opsForValue()
                        .set(key, book, Duration.ofMinutes(10))
                        .onErrorReturn(false)
                        .thenReturn(book))));
    }
}
