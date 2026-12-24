package dev.bookshelf.ch07;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import org.springframework.data.redis.core.Cursor;
import org.springframework.data.redis.core.RedisCallback;
import org.springframework.data.redis.core.RedisOperations;
import org.springframework.data.redis.core.ScanOptions;
import org.springframework.data.redis.core.SessionCallback;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.RedisScript;
import org.springframework.stereotype.Component;

@Component
public class Bulk {

    private final StringRedisTemplate redis;

    public Bulk(StringRedisTemplate redis) {
        this.redis = redis;
    }

    public void saveOneByOne(Map<String, String> entries) {
        entries.forEach((key, value) -> redis.opsForValue().set(key, value));
    }

    /** Sends all commands without waiting for each reply. */
    public List<Object> savePipelined(Map<String, String> entries) {
        return redis.executePipelined((RedisCallback<Object>) connection -> {
            entries.forEach((key, value) -> connection.stringCommands().set(key.getBytes(), value.getBytes()));
            return null; // results are collected by the template
        });
    }

    /** MULTI/EXEC: both counters change, with no other client's command in between. */
    public List<Object> moveStock(String from, String to, long quantity) {
        return redis.execute(new SessionCallback<>() {
            @Override
            @SuppressWarnings("unchecked")
            public <K, V> List<Object> execute(RedisOperations<K, V> operations) {
                var ops = (RedisOperations<String, String>) operations;
                ops.multi();
                ops.opsForValue().decrement(from, quantity);
                ops.opsForValue().increment(to, quantity);
                return ops.exec();
            }
        });
    }

    /** A script runs as one command, so it can check before it acts. Returns the new target stock, or -1. */
    private static final RedisScript<Long> MOVE = RedisScript.of("""
            if tonumber(redis.call('GET', KEYS[1]) or '0') < tonumber(ARGV[1]) then
              return -1
            end
            redis.call('DECRBY', KEYS[1], ARGV[1])
            return redis.call('INCRBY', KEYS[2], ARGV[1])
            """, Long.class);

    public long moveStockIfAvailable(String from, String to, long quantity) {
        return redis.execute(MOVE, List.of(from, to), "" + quantity);
    }

    /** Iterates in small steps and does not block Redis the way KEYS does. */
    public List<String> keysLike(String pattern) {
        List<String> keys = new ArrayList<>();
        try (Cursor<String> cursor = redis.scan(ScanOptions.scanOptions().match(pattern).count(500).build())) {
            cursor.forEachRemaining(keys::add);
        }
        return keys;
    }
}
