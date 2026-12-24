package dev.bookshelf.ch09;

import java.time.Duration;
import java.util.List;
import java.util.concurrent.ThreadLocalRandom;

import org.springframework.boot.cache.autoconfigure.RedisCacheManagerBuilderCustomizer;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.cache.BatchStrategies;
import org.springframework.data.redis.cache.RedisCacheConfiguration;
import org.springframework.data.redis.cache.RedisCacheWriter;
import org.springframework.data.redis.cache.RedisCacheWriter.TtlFunction;
import org.springframework.data.redis.connection.RedisConnectionFactory;
import org.springframework.data.redis.serializer.JacksonJsonRedisSerializer;
import org.springframework.data.redis.serializer.RedisSerializationContext.SerializationPair;

import dev.bookshelf.core.Book;
import tools.jackson.databind.JavaType;
import tools.jackson.databind.json.JsonMapper;

@Configuration
class CacheConfig {

    @Bean
    RedisCacheManagerBuilderCustomizer bookshelfCaches(RedisConnectionFactory connections, JsonMapper mapper) {
        JavaType book = mapper.constructType(Book.class);
        JavaType books = mapper.getTypeFactory().constructCollectionType(List.class, Book.class);

        return builder -> {
            RedisCacheConfiguration defaults = builder.cacheDefaults().disableCachingNullValues();
            builder.cacheWriter(RedisCacheWriter.create(connections, writer -> writer
                            .immediateWrites()                              // wait for Redis on put and evict
                            .batchStrategy(BatchStrategies.scan(1000))      // SCAN, not KEYS, on clear
                            .collectStatistics()))
                    .withCacheConfiguration("books", json(defaults, mapper, book)
                            .entryTtl(jitter(Duration.ofMinutes(10), 0.2)))
                    .withCacheConfiguration("booksByAuthor", json(defaults, mapper, books)
                            .entryTtl(Duration.ofMinutes(1)))
                    .disableCreateOnMissingCache();                         // a typo in a cache name fails fast
        };
    }

    private static RedisCacheConfiguration json(RedisCacheConfiguration base, JsonMapper mapper, JavaType type) {
        return base.serializeValuesWith(
                SerializationPair.fromSerializer(new JacksonJsonRedisSerializer<>(mapper, type)));
    }

    /** Spreads expiry over ttl +/- the given share, so entries written together do not expire together. */
    static TtlFunction jitter(Duration ttl, double share) {
        return (key, value) -> {
            double factor = 1 + ThreadLocalRandom.current().nextDouble(-share, share);
            return Duration.ofMillis((long) (ttl.toMillis() * factor));
        };
    }
}
