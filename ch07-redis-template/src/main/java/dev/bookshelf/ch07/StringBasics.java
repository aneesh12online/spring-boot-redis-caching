package dev.bookshelf.ch07;

import java.time.Duration;
import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class StringBasics {

    private final StringRedisTemplate redis;

    public StringBasics(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void announce(String text) {
        redis.opsForValue().set("shop:banner", text, Duration.ofMinutes(30));
    }

    public String banner() {
        return redis.opsForValue().get("shop:banner");
    }

    /** SET key value KEEPTTL XX: change the text, keep the remaining lifetime. */
    public boolean editBanner(String text) {
        return Boolean.TRUE.equals(redis.opsForValue().set("shop:banner", text, spec -> spec.ifPresent().keepTtl()));
    }

    /** One round trip for many keys. Missing keys come back as null, in order. */
    public List<String> titles(List<String> isbns) {
        return redis.opsForValue().multiGet(isbns.stream().map(isbn -> "title:" + isbn).toList());
    }
}
