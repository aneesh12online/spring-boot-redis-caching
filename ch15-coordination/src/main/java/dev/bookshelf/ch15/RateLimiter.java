package dev.bookshelf.ch15;

import java.time.Duration;
import java.util.List;

import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

/** Token bucket: allows short bursts up to the capacity and a steady rate after that. */
@Component
public class RateLimiter {

    public record Decision(boolean allowed, long remaining, Duration retryAfter) {
    }

    @SuppressWarnings("rawtypes")
    private static final RedisScript<List> TAKE = RedisScript.of("""
            local capacity, per_ms = tonumber(ARGV[1]), tonumber(ARGV[2])
            local t = redis.call('TIME')
            local now = t[1] * 1000 + math.floor(t[2] / 1000)
            local bucket = redis.call('HMGET', KEYS[1], 'tokens', 'at')
            local tokens = tonumber(bucket[1]) or capacity
            tokens = math.min(capacity, tokens + (now - (tonumber(bucket[2]) or now)) * per_ms)
            local allowed, wait = 0, 0
            if tokens >= 1 then
              tokens, allowed = tokens - 1, 1
            else
              wait = math.ceil((1 - tokens) / per_ms)
            end
            redis.call('HSET', KEYS[1], 'tokens', tostring(tokens), 'at', now)
            redis.call('PEXPIRE', KEYS[1], math.ceil(capacity / per_ms))
            return {allowed, math.floor(tokens), wait}
            """, List.class);

    private final StringRedisTemplate redis;

    public RateLimiter(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public Decision take(String client, int capacity, int refillPerSecond) {
        List<?> reply = redis.execute(TAKE, List.of("rate:" + client), "" + capacity, "" + refillPerSecond / 1000.0);
        return new Decision((Long) reply.get(0) == 1, (Long) reply.get(1), Duration.ofMillis((Long) reply.get(2)));
    }
}
