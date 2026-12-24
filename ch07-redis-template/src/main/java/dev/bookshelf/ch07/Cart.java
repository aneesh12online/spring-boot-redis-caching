package dev.bookshelf.ch07;

import java.time.Duration;
import java.util.List;
import java.util.Map;

import org.springframework.data.redis.core.HashOperations;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** One hash per customer: field = ISBN, value = quantity. */
@Component
public class Cart {

    private final StringRedisTemplate redis;
    private final HashOperations<String, String, String> hashes;

    public Cart(StringRedisTemplate redis) {
        this.redis = redis;
        this.hashes = redis.opsForHash();
    }

    public long add(String customer, String isbn, int quantity) {
        long total = hashes.increment(key(customer), isbn, quantity);
        redis.expire(key(customer), Duration.ofDays(7));
        return total;
    }

    /** A price promise for one line only. Needs Redis 7.4 or later (HPEXPIRE). */
    public void reserve(String customer, String isbn, Duration time) {
        hashes.expire(key(customer), time, List.of(isbn));
    }

    public Map<String, String> lines(String customer) {
        return hashes.entries(key(customer));
    }

    private static String key(String customer) {
        return "cart:" + customer;
    }
}
