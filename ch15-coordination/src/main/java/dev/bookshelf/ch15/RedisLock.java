package dev.bookshelf.ch15;

import java.time.Duration;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.function.Function;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

@Component
public class RedisLock {

    /** Deletes the lock only if it is still ours. Works on every Redis and Valkey version. */
    private static final RedisScript<Long> RELEASE = RedisScript.of("""
            if redis.call('GET', KEYS[1]) == ARGV[1] then
              return redis.call('DEL', KEYS[1])
            end
            return 0
            """, Long.class);

    private final StringRedisTemplate redis;

    public RedisLock(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Runs the work if the lock is free. The work receives a fencing token that grows with every lock. */
    public <T> Optional<T> tryWithLock(String name, Duration lease, Function<Long, T> work) {
        String key = "lock:" + name;
        String owner = UUID.randomUUID().toString();
        if (!Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(key, owner, lease))) {
            return Optional.empty();
        }
        try {
            long fencingToken = redis.opsForValue().increment("fence:" + name);
            return Optional.ofNullable(work.apply(fencingToken));
        } finally {
            redis.execute(RELEASE, List.of(key), owner);
        }
    }
}
