package dev.bookshelf.ch07;

import java.time.LocalDate;
import java.time.Duration;
import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** A sorted set per day: member = ISBN, score = copies sold. */
@Component
public class Bestsellers {

    public record Entry(String isbn, long sold) {
    }

    private final StringRedisTemplate redis;

    public Bestsellers(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void sold(String isbn, int copies, LocalDate day) {
        redis.opsForZSet().incrementScore(key(day), isbn, copies);
        redis.expire(key(day), Duration.ofDays(8));
    }

    public List<Entry> top(int n, LocalDate day) {
        return redis.opsForZSet().reverseRangeWithScores(key(day), 0, n - 1).stream()
                .map(tuple -> new Entry(tuple.getValue(), tuple.getScore().longValue())).toList();
    }

    /** 1 for the best seller, null for a book that sold nothing. */
    public Long rank(String isbn, LocalDate day) {
        Long rank = redis.opsForZSet().reverseRank(key(day), isbn);
        return rank == null ? null : rank + 1;
    }

    public List<Entry> topOfWeek(int n, LocalDate lastDay) {
        List<String> days = lastDay.minusDays(6).datesUntil(lastDay.plusDays(1)).map(Bestsellers::key).toList();
        String target = "bestsellers:week:" + lastDay;
        redis.opsForZSet().unionAndStore(days.getFirst(), days.subList(1, 7), target);
        redis.expire(target, Duration.ofMinutes(10));
        return redis.opsForZSet().reverseRangeWithScores(target, 0, n - 1).stream()
                .map(tuple -> new Entry(tuple.getValue(), tuple.getScore().longValue())).toList();
    }

    private static String key(LocalDate day) {
        return "bestsellers:" + day;
    }
}
