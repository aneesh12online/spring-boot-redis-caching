package dev.bookshelf.ch07;

import java.time.LocalDate;
import java.util.List;
import java.util.Set;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
public class Visits {

    private static final int KEEP = 10;

    private final StringRedisTemplate redis;

    public Visits(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public long viewed(String customer, String isbn, LocalDate day) {
        String recent = "recent:" + customer;
        redis.opsForList().remove(recent, 0, isbn);     // no duplicates
        redis.opsForList().leftPush(recent, isbn);      // newest first
        redis.opsForList().trim(recent, 0, KEEP - 1);   // bounded
        redis.opsForHyperLogLog().add("visitors:" + day, customer);
        return redis.opsForValue().increment("views:" + isbn);
    }

    public List<String> recentlyViewed(String customer) {
        return redis.opsForList().range("recent:" + customer, 0, -1);
    }

    /** Approximate (0.81% standard error), in at most 12 KB however many visitors there are. */
    public long uniqueVisitors(LocalDate day) {
        return redis.opsForHyperLogLog().size("visitors:" + day);
    }

    public void tag(String isbn, String... tags) {
        for (String tag : tags) {
            redis.opsForSet().add("tag:" + tag, isbn);
        }
    }

    public Set<String> withAllTags(String first, String... others) {
        return redis.opsForSet().intersect("tag:" + first, List.of(others).stream().map(t -> "tag:" + t).toList());
    }
}
