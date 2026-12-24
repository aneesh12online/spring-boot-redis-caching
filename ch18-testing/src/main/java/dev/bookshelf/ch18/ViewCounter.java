package dev.bookshelf.ch18;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class ViewCounter {

    private final StringRedisTemplate redis;

    public ViewCounter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public long viewed(String isbn) {
        return redis.opsForValue().increment("views:" + isbn);
    }
}
