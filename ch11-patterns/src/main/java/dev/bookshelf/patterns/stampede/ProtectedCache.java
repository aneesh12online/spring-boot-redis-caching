package dev.bookshelf.patterns.stampede;

import java.time.Duration;
import java.util.UUID;
import java.util.concurrent.ThreadLocalRandom;
import java.util.function.Supplier;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

/** Several answers to the question "who reloads an expired entry?" */
@Component
public class ProtectedCache {

    /** Marker for "we looked, and there is nothing". */
    static final String ABSENT = "\u0000absent";

    private final StringRedisTemplate redis;

    public ProtectedCache(StringRedisTemplate redis) {
        this.redis = redis;
    }

    /** Everyone who misses loads. */
    public String unprotected(String key, Duration ttl, Supplier<String> loader) {
        String value = redis.opsForValue().get(key);
        if (value == null) {
            value = loader.get();
            redis.opsForValue().set(key, value, ttl);
        }
        return value;
    }

    /** One caller in the whole cluster loads. The others wait for the value to appear. */
    public String singleFlight(String key, Duration ttl, Supplier<String> loader) {
        String lockKey = "lock:" + key;
        String token = UUID.randomUUID().toString();
        long giveUpAt = System.nanoTime() + Duration.ofSeconds(2).toNanos();
        while (System.nanoTime() < giveUpAt) {
            String value = redis.opsForValue().get(key);
            if (value != null) {
                return value;
            }
            if (Boolean.TRUE.equals(redis.opsForValue().setIfAbsent(lockKey, token, Duration.ofSeconds(5)))) {
                try {
                    // Someone may have finished between our GET and our lock.
                    return unprotected(key, ttl, loader);
                } finally {
                    if (token.equals(redis.opsForValue().get(lockKey))) { // Chapter 15 makes this step atomic
                        redis.delete(lockKey);
                    }
                }
            }
            pause(Duration.ofMillis(20));
        }
        return loader.get(); // the lock holder is too slow or dead: answer the user anyway
    }

    /**
     * Probabilistic early refresh (XFetch). The closer the expiry and the slower the load, the more
     * likely it is that one caller reloads while everybody else still gets the old value.
     */
    public String earlyRefresh(String key, Duration ttl, Supplier<String> loader) {
        String stored = redis.opsForValue().get(key);
        if (stored != null) {
            String[] parts = stored.split("\\|", 3); // load time | expiry | value
            double loadMillis = Double.parseDouble(parts[0]);
            long expiresAt = Long.parseLong(parts[1]);
            double headStart = loadMillis * -Math.log(1 - ThreadLocalRandom.current().nextDouble());
            if (System.currentTimeMillis() + headStart < expiresAt) {
                return parts[2];
            }
        }
        long start = System.currentTimeMillis();
        String value = loader.get();
        long now = System.currentTimeMillis();
        redis.opsForValue().set(key, (now - start) + "|" + (now + ttl.toMillis()) + "|" + value, ttl);
        return value;
    }

    /**
     * Soft expiry. After {@code fresh} one caller reloads, and everyone else keeps getting the old value,
     * which stays in Redis for the longer {@code keep} time.
     */
    public String softExpiry(String key, Duration fresh, Duration keep, Supplier<String> loader) {
        String stored = redis.opsForValue().get(key);
        if (stored == null) {
            return singleFlight(key, keep, () -> stamp(fresh, loader.get())).split("\\|", 2)[1];
        }
        String[] parts = stored.split("\\|", 2); // fresh until | value
        boolean stale = System.currentTimeMillis() > Long.parseLong(parts[0]);
        if (stale && Boolean.TRUE.equals(redis.opsForValue().setIfAbsent("refresh:" + key, "1", Duration.ofSeconds(5)))) {
            try {
                String value = loader.get();
                redis.opsForValue().set(key, stamp(fresh, value), keep);
                return value;
            } finally {
                redis.delete("refresh:" + key);
            }
        }
        return parts[1];
    }

    private static String stamp(Duration fresh, String value) {
        return (System.currentTimeMillis() + fresh.toMillis()) + "|" + value;
    }

    /** Remembers for a short time that there is nothing to find. */
    public String withNegativeCaching(String key, Duration ttl, Duration absentTtl, Supplier<String> loader) {
        String value = redis.opsForValue().get(key);
        if (value == null) {
            value = loader.get();
            redis.opsForValue().set(key, value == null ? ABSENT : value, value == null ? absentTtl : ttl);
        }
        return ABSENT.equals(value) ? null : value;
    }

    private static void pause(Duration duration) {
        try {
            Thread.sleep(duration);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
        }
    }
}
