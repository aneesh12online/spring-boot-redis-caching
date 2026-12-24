package dev.bookshelf.patterns.invalidation;

import java.time.Duration;
import java.util.function.Supplier;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Invalidates a whole group of keys by raising one number that is part of every key. */
@Component
public class AuthorPages {

    private final StringRedisTemplate redis;

    public AuthorPages(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public String page(String author, int page, Supplier<String> renderer) {
        String generation = redis.opsForValue().get("gen:" + author);
        String key = "author-page:%s:g%s:%d".formatted(author, generation == null ? "0" : generation, page);
        String html = redis.opsForValue().get(key);
        if (html == null) {
            html = renderer.get();
            redis.opsForValue().set(key, html, Duration.ofMinutes(5));
        }
        return html;
    }

    public void invalidateAll(String author) {
        redis.opsForValue().increment("gen:" + author);
    }
}
